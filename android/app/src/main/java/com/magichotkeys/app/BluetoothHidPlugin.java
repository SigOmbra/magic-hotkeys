package com.magichotkeys.app;

import android.Manifest;
import android.app.Activity;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothHidDevice;
import android.bluetooth.BluetoothHidDeviceAppSdpSettings;
import android.bluetooth.BluetoothProfile;
import android.content.Intent;
import android.content.pm.ActivityInfo;
import android.net.Uri;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;

import com.getcapacitor.JSArray;
import com.getcapacitor.JSObject;
import com.getcapacitor.Plugin;
import com.getcapacitor.PluginCall;
import com.getcapacitor.PluginMethod;
import com.getcapacitor.PermissionState;
import com.getcapacitor.annotation.CapacitorPlugin;
import com.getcapacitor.annotation.ActivityCallback;
import com.getcapacitor.annotation.Permission;
import com.getcapacitor.annotation.PermissionCallback;

import org.json.JSONException;

import java.util.concurrent.Executor;
import java.util.List;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import androidx.activity.result.ActivityResult;

@CapacitorPlugin(
    name = "BluetoothHid",
    permissions = {
        @Permission(
            alias = "nearbyDevices",
            strings = { Manifest.permission.BLUETOOTH_CONNECT, Manifest.permission.BLUETOOTH_ADVERTISE }
        )
    }
)
public class BluetoothHidPlugin extends Plugin {
    private static final int HID_REPORT_ID = 1;
    private static final byte[] KEYBOARD_DESCRIPTOR = new byte[] {
        0x05, 0x01, 0x09, 0x06, (byte) 0xA1, 0x01, (byte) 0x85, 0x01,
        0x05, 0x07, 0x19, (byte) 0xE0, 0x29, (byte) 0xE7, 0x15, 0x00,
        0x25, 0x01, 0x75, 0x01, (byte) 0x95, 0x08, (byte) 0x81, 0x02,
        (byte) 0x95, 0x01, 0x75, 0x08, (byte) 0x81, 0x01,
        (byte) 0x95, 0x06, 0x75, 0x08, 0x15, 0x00, 0x25, 0x65,
        0x05, 0x07, 0x19, 0x00, 0x29, 0x65, (byte) 0x81, 0x00,
        (byte) 0xC0
    };

    private BluetoothAdapter adapter;
    private BluetoothHidDevice hidDevice;
    private BluetoothDevice connectedDevice;
    private PluginCall startCall;
    private boolean appRegistered;
    private Runnable pendingKeyRelease;
    private BluetoothHidDevice pendingReleaseDevice;
    private BluetoothDevice pendingReleaseTarget;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Executor mainExecutor = command -> handler.post(command);

    @PluginMethod
    public void importProfile(PluginCall call) {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("application/json");
        intent.putExtra(Intent.EXTRA_MIME_TYPES, new String[] { "application/json", "text/json" });
        startActivityForResult(call, intent, "importProfileResult");
    }

    @ActivityCallback
    private void importProfileResult(PluginCall call, ActivityResult result) {
        if (call == null) return;
        if (result.getResultCode() != Activity.RESULT_OK || result.getData() == null || result.getData().getData() == null) {
            call.resolve(new JSObject().put("cancelled", true));
            return;
        }
        Uri uri = result.getData().getData();
        try (InputStream input = getContext().getContentResolver().openInputStream(uri);
             ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            if (input == null) throw new java.io.IOException("Could not read the selected file.");
            byte[] buffer = new byte[8192];
            int count;
            while ((count = input.read(buffer)) != -1) output.write(buffer, 0, count);
            call.resolve(new JSObject().put("content", output.toString(StandardCharsets.UTF_8.name())));
        } catch (Exception error) {
            call.reject("Could not read the selected backup file.", error);
        }
    }

    @PluginMethod
    public void exportProfile(PluginCall call) {
        String fileName = call.getString("fileName", "magic-hotkeys.json");
        Intent intent = new Intent(Intent.ACTION_CREATE_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("application/json");
        intent.putExtra(Intent.EXTRA_TITLE, fileName);
        startActivityForResult(call, intent, "exportProfileResult");
    }

    @ActivityCallback
    private void exportProfileResult(PluginCall call, ActivityResult result) {
        if (call == null) return;
        if (result.getResultCode() != Activity.RESULT_OK || result.getData() == null || result.getData().getData() == null) {
            call.resolve(new JSObject().put("cancelled", true));
            return;
        }
        String content = call.getString("content", "{}");
        Uri uri = result.getData().getData();
        try (OutputStream output = getContext().getContentResolver().openOutputStream(uri, "w")) {
            if (output == null) throw new java.io.IOException("Could not open the selected destination.");
            output.write(content.getBytes(StandardCharsets.UTF_8));
            output.flush();
            call.resolve(new JSObject().put("saved", true));
        } catch (Exception error) {
            call.reject("Could not save the backup file.", error);
        }
    }

    private final BluetoothHidDevice.Callback hidCallback = new BluetoothHidDevice.Callback() {
        @Override
        public void onAppStatusChanged(BluetoothDevice pluggedDevice, boolean registered) {
            appRegistered = registered;
            if (registered) {
                refreshConnectedDevice();
                if (pluggedDevice != null && connectedDevice == null) {
                    try {
                        hidDevice.connect(pluggedDevice);
                    } catch (SecurityException ignored) {
                        emitStatus();
                    }
                }
            } else {
                releasePendingKeys();
                connectedDevice = null;
            }
            emitStatus();
            if (registered) {
                if (startCall != null) {
                    startCall.resolve(new JSObject().put("ready", true).put("message", "Ready. Pair Magic Hotkeys from the tablet’s Bluetooth settings."));
                    startCall = null;
                }
                try {
                    if (pluggedDevice != null) return;
                    Intent discoverable = new Intent(BluetoothAdapter.ACTION_REQUEST_DISCOVERABLE);
                    discoverable.putExtra(BluetoothAdapter.EXTRA_DISCOVERABLE_DURATION, 300);
                    getActivity().startActivity(discoverable);
                } catch (Exception ignored) {
                    // The OS may already have an active discoverability prompt.
                }
            } else if (startCall != null) {
                startCall.reject("Android could not register the Bluetooth keyboard service.");
                startCall = null;
            }
        }

        @Override
        public void onConnectionStateChanged(BluetoothDevice device, int state) {
            if (state == BluetoothProfile.STATE_CONNECTED) connectedDevice = device;
            else if (connectedDevice != null && connectedDevice.equals(device)) connectedDevice = null;
            emitStatus();
        }
    };

    @PluginMethod
    public void startHid(PluginCall call) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) {
            call.reject("Bluetooth keyboard mode needs Android 9 or newer.");
            return;
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && getPermissionState("nearbyDevices") != PermissionState.GRANTED) {
            requestPermissionForAlias("nearbyDevices", call, "startAfterPermission");
            return;
        }
        startHidNow(call);
    }

    @PluginMethod
    public void getStatus(PluginCall call) {
        refreshConnectedDevice();
        JSObject status = new JSObject();
        status.put("ready", appRegistered);
        status.put("connected", connectedDevice != null);
        if (connectedDevice != null) {
            try {
                status.put("deviceName", connectedDevice.getName());
            } catch (SecurityException ignored) {
                status.put("deviceName", "Tablet");
            }
        }
        call.resolve(status);
    }

    private void refreshConnectedDevice() {
        connectedDevice = null;
        if (!appRegistered || hidDevice == null) return;
        try {
            List<BluetoothDevice> devices = hidDevice.getConnectedDevices();
            if (devices != null && !devices.isEmpty()) connectedDevice = devices.get(0);
        } catch (SecurityException ignored) {
            // Permission is checked before HID registration; status remains disconnected if revoked.
        }
    }

    @PermissionCallback
    private void startAfterPermission(PluginCall call) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && getPermissionState("nearbyDevices") != PermissionState.GRANTED) {
            call.reject("Allow nearby devices so Magic Hotkeys can connect over Bluetooth.");
            return;
        }
        startHidNow(call);
    }

    private void startHidNow(PluginCall call) {
        try {
            adapter = BluetoothAdapter.getDefaultAdapter();
            if (adapter == null) {
                call.reject("This phone does not have Bluetooth.");
                return;
            }
            if (!adapter.isEnabled()) {
                call.reject("Turn on Bluetooth in Android settings, then try again.");
                return;
            }
            startCall = call;
            boolean requested = adapter.getProfileProxy(getActivity(), new BluetoothProfile.ServiceListener() {
                @Override
                public void onServiceConnected(int profile, BluetoothProfile proxy) {
                    if (profile != BluetoothProfile.HID_DEVICE) return;
                    hidDevice = (BluetoothHidDevice) proxy;
                    BluetoothHidDeviceAppSdpSettings settings = new BluetoothHidDeviceAppSdpSettings(
                        "Magic Hotkeys", "Bluetooth drawing shortcut pad", "Magic Hotkeys",
                        BluetoothHidDevice.SUBCLASS1_KEYBOARD, KEYBOARD_DESCRIPTOR
                    );
                    boolean accepted = hidDevice.registerApp(settings, null, null, mainExecutor, hidCallback);
                    if (!accepted && startCall != null) {
                        startCall.reject("Android did not accept keyboard registration. Try turning Bluetooth off and on.");
                        startCall = null;
                    }
                }

                @Override
                public void onServiceDisconnected(int profile) {
                    if (profile == BluetoothProfile.HID_DEVICE) {
                        hidDevice = null;
                        connectedDevice = null;
                        appRegistered = false;
                        emitStatus();
                    }
                }
            }, BluetoothProfile.HID_DEVICE);
            if (!requested) {
                startCall = null;
                call.reject("Android could not open its Bluetooth keyboard service.");
            }
        } catch (SecurityException error) {
            startCall = null;
            call.reject("Android denied Bluetooth access. Allow nearby devices in app permissions.", error);
        }
    }

    @PluginMethod
    public void stopHid(PluginCall call) {
        try {
            releasePendingKeys();
            if (hidDevice != null && appRegistered) hidDevice.unregisterApp();
            appRegistered = false;
            connectedDevice = null;
            emitStatus();
            call.resolve();
        } catch (SecurityException error) {
            call.reject("Could not disconnect the Bluetooth keyboard.", error);
        }
    }

    @PluginMethod
    public void sendKeys(PluginCall call) {
        try {
            if (hidDevice == null || !appRegistered || connectedDevice == null) {
                call.reject("Pair this phone with the tablet in Bluetooth settings first.");
                return;
            }
            JSArray keys = call.getArray("keys");
            if (keys == null || keys.length() == 0) {
                call.reject("This shortcut has no keys.");
                return;
            }
            int modifiers = 0;
            int keyCode = 0;
            for (int index = 0; index < keys.length(); index++) {
                String key = String.valueOf(keys.get(index));
                switch (key) {
                    case "Ctrl": modifiers |= 0x01; break;
                    case "Shift": modifiers |= 0x02; break;
                    case "Alt": modifiers |= 0x04; break;
                    case "Meta": modifiers |= 0x08; break;
                    default:
                        if (keyCode != 0) {
                            call.reject("A shortcut can include only one non-modifier key.");
                            return;
                        }
                        keyCode = mapKey(key);
                        if (keyCode == 0) {
                            call.reject("This key is not supported by the Bluetooth keyboard.");
                            return;
                        }
                }
            }
            final byte[] pressed = new byte[] { (byte) modifiers, 0, (byte) keyCode, 0, 0, 0, 0, 0 };
            final BluetoothDevice target = connectedDevice;
            if (!releasePendingKeys()) {
                call.reject("Could not release the previous key press. Reconnect the tablet and try again.");
                return;
            }
            if (!hidDevice.sendReport(target, HID_REPORT_ID, pressed)) {
                call.reject("Could not send the shortcut to the tablet.");
                return;
            }
            pendingReleaseDevice = hidDevice;
            pendingReleaseTarget = target;
            pendingKeyRelease = () -> {
                BluetoothHidDevice releaseDevice = pendingReleaseDevice;
                BluetoothDevice releaseTarget = pendingReleaseTarget;
                pendingKeyRelease = null;
                pendingReleaseDevice = null;
                pendingReleaseTarget = null;
                if (releaseDevice != null && releaseTarget != null) {
                    try {
                        releaseDevice.sendReport(releaseTarget, HID_REPORT_ID, new byte[8]);
                    } catch (SecurityException ignored) {
                        emitStatus();
                    }
                }
            };
            handler.postDelayed(pendingKeyRelease, 80);
            call.resolve(new JSObject().put("sent", true));
        } catch (JSONException | SecurityException error) {
            call.reject("Could not send this shortcut.", error);
        }
    }

    private boolean releasePendingKeys() {
        if (pendingKeyRelease == null) return true;
        handler.removeCallbacks(pendingKeyRelease);
        BluetoothHidDevice releaseDevice = pendingReleaseDevice;
        BluetoothDevice releaseTarget = pendingReleaseTarget;
        pendingKeyRelease = null;
        pendingReleaseDevice = null;
        pendingReleaseTarget = null;
        if (releaseDevice == null || releaseTarget == null) return true;
        try {
            return releaseDevice.sendReport(releaseTarget, HID_REPORT_ID, new byte[8]);
        } catch (SecurityException ignored) {
            return false;
        }
    }

    @PluginMethod
    public void setOrientation(PluginCall call) {
        String orientation = call.getString("orientation", "landscape");
        Activity activity = getActivity();
        if (activity != null) {
            int requested = "portrait".equals(orientation)
                ? ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
                : ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE;
            activity.setRequestedOrientation(requested);
        }
        call.resolve();
    }

    private int mapKey(String key) {
        if (key.length() == 1) {
            char value = Character.toUpperCase(key.charAt(0));
            if (value >= 'A' && value <= 'Z') return 0x04 + value - 'A';
            if (value >= '1' && value <= '9') return 0x1E + value - '1';
            if (value == '0') return 0x27;
        }
        if (key.matches("F([1-9]|1[0-2])")) return 0x3A + Integer.parseInt(key.substring(1)) - 1;
        if (key.matches("Keypad[0-9]")) {
            int digit = Integer.parseInt(key.substring("Keypad".length()));
            return digit == 0 ? 0x62 : 0x58 + digit;
        }
        switch (key) {
            case "-": return 0x2D;
            case "=": return 0x2E;
            case "[": return 0x2F;
            case "]": return 0x30;
            case "\\": return 0x31;
            case ";": return 0x33;
            case "'": return 0x34;
            case "`": return 0x35;
            case ",": return 0x36;
            case ".": return 0x37;
            case "/": return 0x38;
            case "CapsLock": return 0x39;
            case "Enter": return 0x28;
            case "Escape": return 0x29;
            case "Backspace": return 0x2A;
            case "Tab": return 0x2B;
            case "Space": return 0x2C;
            case "Delete": return 0x4C;
            case "Home": return 0x4A;
            case "PageUp": return 0x4B;
            case "End": return 0x4D;
            case "PageDown": return 0x4E;
            case "PrintScreen": return 0x46;
            case "ScrollLock": return 0x47;
            case "Pause": return 0x48;
            case "Insert": return 0x49;
            case "NumLock": return 0x53;
            case "KeypadDivide": return 0x54;
            case "KeypadMultiply": return 0x55;
            case "KeypadSubtract": return 0x56;
            case "KeypadAdd": return 0x57;
            case "KeypadEnter": return 0x58;
            case "KeypadDecimal": return 0x63;
            case "ContextMenu": return 0x65;
            case "ArrowRight": return 0x4F;
            case "ArrowLeft": return 0x50;
            case "ArrowDown": return 0x51;
            case "ArrowUp": return 0x52;
            default: return 0;
        }
    }

    private void emitStatus() {
        JSObject status = new JSObject();
        status.put("ready", appRegistered);
        status.put("connected", connectedDevice != null);
        if (connectedDevice != null) {
            try {
                status.put("deviceName", connectedDevice.getName());
            } catch (SecurityException ignored) {
                status.put("deviceName", "Tablet");
            }
        }
        notifyListeners("status", status);
    }
}
