<template>
  <q-page class="magic-page" :class="['layout-' + appSettings.orientation, { 'fullscreen-mode': fullscreenMode }]" :style="themeStyle">
    <header class="topbar">
      <div class="brand">
        <img src="/magic-hotkeys-logo.png" alt="Magic Hotkeys" />
        <div>
          <div class="brand-title">Magic Hotkeys</div>
          <div class="brand-subtitle">Your drawing shortcut pad</div>
        </div>
      </div>

      <div class="top-actions">
        <div class="connection-state" :class="{ connected: bluetoothConnected, pairing: bluetoothReady && !bluetoothConnected }">
          <span class="connection-dot"></span>
          {{ bluetoothConnected ? "Connected" : bluetoothReady ? "Ready to pair" : "Not connected" }}
        </div>
        <q-btn
          unelevated
          class="connect-button"
          :icon="bluetoothConnected ? 'bluetooth_connected' : 'bluetooth'"
          :label="bluetoothConnected ? 'Disconnect' : bluetoothBusy ? 'Checking Bluetooth…' : bluetoothReady ? 'Cancel pairing' : 'Connect tablet'"
          :disable="bluetoothBusy"
          @click="toggleBluetooth"
        />
        <q-btn flat round icon="tune" aria-label="Customize" @click="settingsOpen = true" />
      </div>
    </header>

    <main class="workspace">
      <section class="pad-area">
        <div class="section-heading">
          <div>
            <div class="eyebrow">CONTROL PAD</div>
            <h1>{{ activeProfile.name }}</h1>
            <p>Tap a shortcut to send it to your tablet.</p>
          </div>
          <div class="pad-actions">
            <q-btn flat round icon="file_download" aria-label="Export profile" @click="exportProfile" />
            <q-btn v-if="isNativeApp" flat round icon="file_upload" aria-label="Import profile" @click="pickProfile" />
            <q-btn
              flat round
              :icon="fullscreenMode ? 'fullscreen_exit' : 'fullscreen'"
              :aria-label="fullscreenMode ? 'Exit full screen' : 'Use full screen'"
              @click="toggleFullscreen"
            >
              <q-tooltip>{{ fullscreenMode ? 'Exit full screen' : 'Use full screen' }}</q-tooltip>
            </q-btn>
            <q-file
              v-if="!isNativeApp"
              v-model="profileFile"
              accept="application/json,.json"
              class="profile-import"
              borderless
              @update:model-value="importProfile"
            >
              <template #prepend>
                <q-icon name="file_upload" />
              </template>
              <q-tooltip>Import a saved profile</q-tooltip>
            </q-file>
            <q-btn
              unelevated
              class="add-button"
              icon="add"
              label="Add button"
              no-caps
              @click="openEditor()"
            />
          </div>
        </div>

        <div class="pad-shell">
          <div class="pad-topline">
            <span v-if="!fullscreenMode"><q-icon name="drag_indicator" /> Customize each key in Settings</span>
            <span v-if="!fullscreenMode" class="orientation-tag"><q-icon name="screen_rotation" /> Landscape ready · Portrait supported</span>
            <q-btn v-else dense flat icon="fullscreen_exit" label="Exit full screen" no-caps @click="toggleFullscreen" />
          </div>
          <div class="hotkey-grid">
            <button
              v-for="button in activeProfile.buttons"
              :key="button.id"
              class="hotkey-button"
              :style="hotkeyStyle(button)"
              @click="activateHotkey($event, button)"
              @contextmenu.prevent="editHotkey(button)"
            >
              <span class="shortcut-label">{{ formatShortcut(button.keys, button.mode === 'sequence') }}</span>
              <span class="hotkey-name">{{ button.name }}</span>
              <q-btn
                v-if="!fullscreenMode"
                round flat dense icon="edit"
                class="hotkey-edit"
                aria-label="Edit button"
                @click.stop="openEditor(button)"
              />
            </button>
            <div v-if="!activeProfile.buttons.length" class="empty-pad">
              <q-icon name="touch_app" size="34px" />
              <span>Add your first shortcut button</span>
            </div>
          </div>
          <div v-if="!fullscreenMode" class="pad-footnote">
            <q-icon name="info" /> Right-click a shortcut to edit it. Your layout is saved on this device.
          </div>
        </div>
      </section>

      <aside class="side-panel">
        <div class="panel-heading">
          <div class="eyebrow">QUICK SETUP</div>
          <h2>Make it yours</h2>
        </div>

        <div class="quick-appearance">
          <div class="settings-section-title">Appearance</div>
          <div class="theme-color-grid">
            <div class="theme-color-setting">
              <label>Accent color</label>
              <div class="color-options">
                <button v-for="color in accentPalette" :key="color.value" class="color-swatch" :style="{ background: color.value }" :class="{ selected: appSettings.accent === color.value }" :aria-label="color.name" @click="appSettings.accent = color.value" />
                <label class="custom-color" title="Choose custom accent color"><q-icon name="colorize" /><input v-model="appSettings.accent" type="color" aria-label="Custom accent color" /></label>
              </div>
            </div>
            <div class="theme-color-setting">
              <label>Main theme color</label>
              <div class="color-options">
                <button v-for="color in backgroundPalette" :key="color.value" class="color-swatch" :style="{ background: color.value }" :class="{ selected: appSettings.background === color.value }" :aria-label="color.name" @click="appSettings.background = color.value" />
                <label class="custom-color" title="Choose custom theme color"><q-icon name="colorize" /><input v-model="appSettings.background" type="color" aria-label="Custom main theme color" /></label>
              </div>
            </div>
            <div class="theme-color-setting">
              <label>Text color</label>
              <div class="color-options">
                <button v-for="color in textPalette" :key="color.value" class="color-swatch" :style="{ background: color.value }" :class="{ selected: appSettings.textColor === color.value }" :aria-label="color.name" @click="appSettings.textColor = color.value" />
                <label class="custom-color" title="Choose custom text color"><q-icon name="colorize" /><input v-model="appSettings.textColor" type="color" aria-label="Custom text color" /></label>
              </div>
            </div>
          </div>
          <div class="setting-block">
            <label for="settings-font">Font</label>
            <q-select id="settings-font" v-model="appSettings.font" dense outlined emit-value map-options :options="fontOptions" />
          </div>
          <div class="setting-block">
            <div class="setting-label-row"><label>Button size</label><span>{{ appSettings.buttonScale }}%</span></div>
            <q-slider v-model="appSettings.buttonScale" :min="70" :max="135" :step="5" :color="appSettings.accent" />
          </div>
          <div class="setting-block">
            <label>Screen orientation</label>
            <div class="orientation-options">
              <button :class="{ active: appSettings.orientation === 'landscape' }" @click="setOrientation('landscape')"><q-icon name="stay_current_landscape" /> Landscape</button>
              <button :class="{ active: appSettings.orientation === 'portrait' }" @click="setOrientation('portrait')"><q-icon name="stay_current_portrait" /> Portrait</button>
            </div>
          </div>
        </div>

        <div class="setting-block">
          <label for="profile-name">Profile name</label>
          <q-input id="profile-name" v-model="activeProfile.name" dense outlined maxlength="32" />
        </div>

        <div class="save-note">
          <q-icon name="cloud_done" /> Saved to this phone automatically
        </div>
      </aside>
    </main>

    <q-dialog v-model="editorOpen" persistent>
      <q-card class="editor-card">
        <q-card-section class="editor-heading">
          <div>
            <div class="eyebrow">CUSTOM SHORTCUT</div>
            <div class="text-h6">{{ editingButton ? "Edit button" : "New button" }}</div>
          </div>
          <q-btn flat round dense icon="close" v-close-popup />
        </q-card-section>
        <q-card-section class="editor-fields">
          <q-input v-model="draft.name" outlined label="Button name (e.g. UNDO)" maxlength="20" />
          <div class="shortcut-builder">
            <div class="field-label">Button action</div>
            <q-btn-toggle
              v-model="draft.mode"
              spread
              no-caps
              unelevated
              :toggle-color="appSettings.accent"
              :options="[{ label: 'Shortcut', value: 'shortcut' }, { label: 'Key sequence', value: 'sequence' }]"
            />
            <div v-if="draft.mode === 'shortcut'" class="shortcut-selects">
              <q-select v-model="draft.modifiers" multiple outlined label="Modifiers" :options="modifierOptions" emit-value map-options use-chips :color="appSettings.accent" />
              <q-select
                v-model="draft.key"
                outlined
                label="Key"
                :options="keyOptions"
                :color="appSettings.accent"
                use-input
                input-debounce="0"
                @filter="filterKeys"
              />
            </div>
            <div v-else class="sequence-builder">
              <div class="sequence-input">
                <q-select
                  v-model="draft.key"
                  outlined
                  label="Choose a key"
                  :options="keyOptions"
                  :color="appSettings.accent"
                  use-input
                  input-debounce="0"
                  @filter="filterKeys"
                />
                <q-btn unelevated class="add-button" icon="add" label="Add key" no-caps :disable="!draft.key || draft.sequenceKeys.length >= 32" @click="addSequenceKey" />
              </div>
              <div v-if="draft.sequenceKeys.length" class="sequence-keys">
                <q-chip v-for="(key, index) in draft.sequenceKeys" :key="`${index}-${key}`" removable @remove="removeSequenceKey(index)">
                  {{ index + 1 }}. {{ key }}
                </q-chip>
              </div>
              <div v-else class="sequence-help">Add keys in the order you want the tablet to press them. You can add the same key more than once.</div>
            </div>
            <div class="shortcut-preview">
              {{ draft.mode === 'sequence' ? formatShortcut(draft.sequenceKeys, true) : formatShortcut([...draft.modifiers, draft.key]) }}
            </div>
          </div>
          <div class="layout-editor">
            <div class="field-label">Button layout</div>
            <div class="layout-fields">
              <q-input v-model.number="draft.column" type="number" min="1" max="12" outlined label="Column" />
              <q-input v-model.number="draft.row" type="number" min="1" max="4" outlined label="Row" />
              <q-input v-model.number="draft.width" type="number" min="1" max="6" outlined label="Width" />
              <q-input v-model.number="draft.height" type="number" min="1" max="2" outlined label="Height" />
            </div>
            <div class="text-caption text-grey-7">Choose the position and size within the 12-column button pad.</div>
          </div>
        </q-card-section>
        <q-card-actions align="between" class="editor-actions">
          <q-btn v-if="editingButton" flat color="negative" icon="delete_outline" label="Delete" @click="deleteButton" />
          <q-space v-else />
          <div class="row q-gutter-sm">
            <q-btn flat label="Cancel" v-close-popup />
            <q-btn unelevated class="add-button" label="Save button" :disable="!draft.name.trim() || (draft.mode === 'shortcut' ? !draft.key : !draft.sequenceKeys.length)" @click="saveButton" />
          </div>
        </q-card-actions>
      </q-card>
    </q-dialog>

    <q-dialog v-model="settingsOpen">
      <q-card class="settings-dialog">
        <q-card-section>
          <div class="eyebrow">MAGIC HOTKEYS</div>
          <div class="text-h6">Profile backups</div>
        </q-card-section>
        <q-card-section class="settings-content q-pt-none">
          <div class="settings-section">
            <div class="settings-section-title">Profiles and backup</div>
            <p>Import or export a JSON backup of your profiles, shortcuts, and appearance settings.</p>
            <div class="settings-actions">
              <q-btn outline icon="file_upload" label="Import backup" no-caps @click="pickProfile" />
              <q-btn unelevated class="add-button" icon="file_download" label="Export backup" no-caps @click="exportProfile" />
            </div>
          </div>
        </q-card-section>
        <q-card-actions align="right"><q-btn flat label="Done" v-close-popup /></q-card-actions>
      </q-card>
    </q-dialog>

    <q-dialog v-model="noticeOpen">
      <q-card class="notice-card">
        <q-card-section>
          <div class="notice-icon"><q-icon name="bluetooth_disabled" /></div>
          <div class="text-h6 q-mt-md">Bluetooth HID needs the Android build</div>
          <p class="text-grey-7 q-mb-none">The shortcut pad is ready. Bluetooth keyboard pairing and sending key combinations require the native Android HID service, which isn’t available in the browser preview.</p>
        </q-card-section>
        <q-card-actions align="right"><q-btn unelevated class="add-button" label="Got it" v-close-popup /></q-card-actions>
      </q-card>
    </q-dialog>
  </q-page>
</template>

<script setup lang="ts">
import { computed, onMounted, onUnmounted, reactive, ref, watch } from "vue";
import { useQuasar } from "quasar";
import { Capacitor, registerPlugin } from "@capacitor/core";

interface BluetoothHidBridge {
  startHid(): Promise<{ ready: boolean; message?: string }>;
  getStatus(): Promise<{ ready: boolean; connected: boolean; deviceName?: string }>;
  stopHid(): Promise<void>;
  sendKeys(options: { keys: string[] }): Promise<{ sent: boolean }>;
  importProfile(): Promise<{ content?: string; cancelled?: boolean }>;
  exportProfile(options: { content: string; fileName: string }): Promise<{ saved?: boolean; cancelled?: boolean }>;
  setOrientation(options: { orientation: "landscape" | "portrait" }): Promise<void>;
  addListener(eventName: "status", listener: (status: { ready: boolean; connected: boolean; deviceName?: string }) => void): Promise<{ remove: () => void }>;
}
const BluetoothHid = registerPlugin<BluetoothHidBridge>("BluetoothHid");

interface HotkeyButton {
  id: string;
  name: string;
  keys: string[];
  mode?: "shortcut" | "sequence";
  column: number;
  row: number;
  width: number;
  height: number;
}
interface HotkeyProfile {
  id: string;
  name: string;
  buttons: HotkeyButton[];
}
interface AppSettings {
  activeProfileId: string;
  accent: string;
  background: string;
  textColor: string;
  font: string;
  orientation: "landscape" | "portrait";
  buttonScale: number;
  profiles: HotkeyProfile[];
}
interface ButtonDraft {
  mode: "shortcut" | "sequence";
  name: string;
  modifiers: string[];
  key: string;
  sequenceKeys: string[];
  column: number;
  row: number;
  width: number;
  height: number;
}

const $q = useQuasar();
const isNativeApp = Capacitor.isNativePlatform();
const storageKey = "magic-hotkeys:settings:v1";
const bluetoothAutoStartKey = "magic-hotkeys:bluetooth-auto-start:v1";
const defaultSettings: AppSettings = {
  activeProfileId: "default",
  accent: "#ff633c",
  background: "#17141b",
  textColor: "#ffffff",
  font: "Inter, system-ui, sans-serif",
  orientation: "landscape",
  buttonScale: 100,
  profiles: [{
    id: "default",
    name: "Drawing",
    buttons: [
      { id: "undo", name: "UNDO", keys: ["Ctrl", "Z"], column: 1, row: 1, width: 3, height: 1 },
      { id: "redo", name: "REDO", keys: ["Ctrl", "Shift", "Z"], column: 4, row: 1, width: 3, height: 1 },
      { id: "brush", name: "BRUSH", keys: ["B"], column: 7, row: 1, width: 3, height: 1 },
      { id: "eraser", name: "ERASER", keys: ["E"], column: 10, row: 1, width: 3, height: 1 },
      { id: "save", name: "SAVE", keys: ["Ctrl", "S"], column: 1, row: 2, width: 3, height: 1 },
      { id: "space", name: "PAN", keys: ["Space"], column: 4, row: 2, width: 3, height: 1 }
    ]
  }]
};
const stored = localStorage.getItem(storageKey);
let initialSettings = defaultSettings;
if (stored) {
  try {
    const parsed = JSON.parse(stored) as AppSettings;
    if (Array.isArray(parsed.profiles) && parsed.profiles.length) {
      initialSettings = { ...defaultSettings, ...parsed, profiles: parsed.profiles };
    }
  } catch {
    localStorage.removeItem(storageKey);
  }
}

const appSettings = reactive<AppSettings>(initialSettings);
const settingsOpen = ref(false);
const fullscreenMode = ref(false);
const editorOpen = ref(false);
const noticeOpen = ref(false);
const bluetoothConnected = ref(false);
const bluetoothReady = ref(false);
const bluetoothBusy = ref(false);
const sequenceInProgress = ref(false);
const editingButton = ref<HotkeyButton | null>(null);
const profileFile = ref<File | null>(null);
const draft = reactive<ButtonDraft>({ mode: "shortcut", name: "", modifiers: [], key: "", sequenceKeys: [], column: 1, row: 1, width: 3, height: 1 });
const modifierOptions = [
  { label: "Ctrl", value: "Ctrl" },
  { label: "Alt", value: "Alt" },
  { label: "Shift", value: "Shift" },
  { label: "Meta / Win / Cmd", value: "Meta" }
];
const allKeys = [
  ..."ABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789".split(""),
  "-", "=", "[", "]", "\\", ";", "'", "`", ",", ".", "/",
  "Space", "Enter", "Tab", "Escape", "Backspace", "Delete", "Home", "End",
  "CapsLock", "PrintScreen", "ScrollLock", "Pause", "Insert", "NumLock", "ContextMenu",
  "KeypadDivide", "KeypadMultiply", "KeypadSubtract", "KeypadAdd", "KeypadEnter",
  ...Array.from({ length: 10 }, (_, index) => `Keypad${index}`), "KeypadDecimal",
  "PageUp", "PageDown", "ArrowUp", "ArrowDown", "ArrowLeft", "ArrowRight",
  ...Array.from({ length: 12 }, (_, index) => `F${index + 1}`)
];
const keyOptions = ref(allKeys);
const fontOptions = [
  { label: "Modern", value: "Inter, system-ui, sans-serif" },
  { label: "Rounded", value: "Trebuchet MS, sans-serif" },
  { label: "Classic", value: "Arial, sans-serif" },
  { label: "Mono", value: "ui-monospace, monospace" }
];
const accentPalette = [
  { name: "Hot orange", value: "#ff633c" },
  { name: "Electric purple", value: "#8b5cf6" },
  { name: "Ocean blue", value: "#2388ff" },
  { name: "Mint green", value: "#21b890" },
  { name: "Rose", value: "#ee477a" },
  { name: "Golden", value: "#e0a319" }
];
const backgroundPalette = [
  { name: "Graphite", value: "#17141b" },
  { name: "Midnight", value: "#101827" },
  { name: "Navy", value: "#102a3a" },
  { name: "Plum", value: "#2a1832" },
  { name: "Forest", value: "#152a21" },
  { name: "Slate", value: "#343a46" },
  { name: "Paper", value: "#f1f2f6" }
];
const textPalette = [
  { name: "White", value: "#ffffff" },
  { name: "Soft white", value: "#e8e7ed" },
  { name: "Silver", value: "#c2c6d0" },
  { name: "Ink", value: "#16151a" },
  { name: "Slate text", value: "#414653" }
];

const activeProfile = computed(() =>
  appSettings.profiles.find(profile => profile.id === appSettings.activeProfileId) || appSettings.profiles[0]!
);
const themeStyle = computed(() => ({
  "--accent": appSettings.accent,
  "--app-font": appSettings.font,
  "--main-bg": appSettings.background,
  "--text-color": appSettings.textColor,
  "--surface-bg": `color-mix(in srgb, ${appSettings.background} 88%, white 12%)`,
  "--surface-raised": `color-mix(in srgb, ${appSettings.background} 78%, white 22%)`,
  "--surface-input": `color-mix(in srgb, ${appSettings.background} 92%, white 8%)`
}));

watch(appSettings, value => {
  try {
    localStorage.setItem(storageKey, JSON.stringify(value));
  } catch {
    $q.notify({ type: "negative", message: "Could not save settings on this device." });
  }
}, { deep: true });

function hotkeyStyle(button: HotkeyButton) {
  return {
    gridColumn: `${Math.min(12, Math.max(1, button.column))} / span ${Math.min(6, Math.max(1, button.width))}`,
    gridRow: `${Math.min(4, Math.max(1, button.row))} / span ${Math.min(2, Math.max(1, button.height))}`,
    minHeight: `${78 * appSettings.buttonScale / 100}px`
  };
}

function toggleFullscreen() {
  fullscreenMode.value = !fullscreenMode.value;
}

function formatShortcut(keys: string[], sequence = false) {
  return keys.map(key => key === "Meta" ? "⌘" : key === "Ctrl" ? "⌃" : key === "Alt" ? "⌥" : key === "Shift" ? "⇧" : key).join(sequence ? " → " : " + ");
}

function overlapsExisting(column: number, row: number, width: number, height: number, ignoreId?: string, buttons = activeProfile.value.buttons) {
  return buttons.some(button => {
    if (button.id === ignoreId) return false;
    const otherColumn = Math.min(12, Math.max(1, button.column));
    const otherRow = Math.min(4, Math.max(1, button.row));
    const otherWidth = Math.min(6, Math.max(1, button.width));
    const otherHeight = Math.min(2, Math.max(1, button.height));
    return column < otherColumn + otherWidth && column + width > otherColumn &&
      row < otherRow + otherHeight && row + height > otherRow;
  });
}

function findLayoutSlot(buttons: HotkeyButton[], preferredWidth: number, preferredHeight: number) {
  for (let height = preferredHeight; height >= 1; height--) {
    for (let width = preferredWidth; width >= 1; width--) {
      for (let row = 1; row <= 5 - height; row++) {
        for (let column = 1; column <= 13 - width; column++) {
          if (!overlapsExisting(column, row, width, height, undefined, buttons)) return { column, row, width, height };
        }
      }
    }
  }
  return null;
}

function findOpenSlot() {
  return findLayoutSlot(activeProfile.value.buttons, 3, 1);
}

function repairSavedLayouts() {
  for (const profile of appSettings.profiles) {
    const positioned: HotkeyButton[] = [];
    for (const button of profile.buttons) {
      button.width = Math.min(6, Math.max(1, Number(button.width) || 3));
      button.height = Math.min(2, Math.max(1, Number(button.height) || 1));
      button.column = Math.min(13 - button.width, Math.max(1, Number(button.column) || 1));
      button.row = Math.min(5 - button.height, Math.max(1, Number(button.row) || 1));
      if (overlapsExisting(button.column, button.row, button.width, button.height, button.id, positioned)) {
        const slot = findLayoutSlot(positioned, button.width, button.height);
        if (slot) Object.assign(button, slot);
      }
      positioned.push(button);
    }
  }
}

function openEditor(button?: HotkeyButton) {
  if (fullscreenMode.value) return;
  const openSlot = button ? null : findOpenSlot();
  if (!button && !openSlot) {
    $q.notify({ type: "warning", message: "The button pad is full. Move or resize a button before adding another." });
    return;
  }
  editingButton.value = button || null;
  const keys = button?.keys || [];
  Object.assign(draft, {
    mode: button?.mode || "shortcut",
    name: button?.name || "",
    modifiers: keys.filter(key => ["Ctrl", "Alt", "Shift", "Meta"].includes(key)),
    key: keys.find(key => !["Ctrl", "Alt", "Shift", "Meta"].includes(key)) || "",
    sequenceKeys: button?.mode === "sequence" ? [...keys] : [],
    column: button?.column || openSlot!.column,
    row: button?.row || openSlot!.row,
    width: button?.width || openSlot!.width,
    height: button?.height || 1
  });
  keyOptions.value = allKeys;
  editorOpen.value = true;
}

function addSequenceKey() {
  if (!draft.key || draft.sequenceKeys.length >= 32) return;
  draft.sequenceKeys.push(draft.key);
}

function removeSequenceKey(index: number) {
  draft.sequenceKeys.splice(index, 1);
}

function filterKeys(value: string, update: (callback: () => void) => void) {
  update(() => {
    const query = value.trim().toLowerCase();
    keyOptions.value = query ? allKeys.filter(key => key.toLowerCase().includes(query)) : allKeys;
  });
}

function saveButton() {
  const width = Math.min(6, Math.max(1, Number(draft.width) || 1));
  const height = Math.min(2, Math.max(1, Number(draft.height) || 1));
  const button: HotkeyButton = {
    id: editingButton.value?.id || crypto.randomUUID(),
    name: draft.name.trim().toUpperCase(),
    keys: draft.mode === "sequence" ? [...draft.sequenceKeys] : [...draft.modifiers, draft.key].filter(Boolean),
    mode: draft.mode,
    column: Math.min(13 - width, Math.max(1, Number(draft.column) || 1)),
    row: Math.min(5 - height, Math.max(1, Number(draft.row) || 1)),
    width,
    height
  };
  if (overlapsExisting(button.column, button.row, button.width, button.height, editingButton.value?.id)) {
    $q.notify({ type: "warning", message: "This button overlaps another one. Choose a different position." });
    return;
  }
  const index = activeProfile.value.buttons.findIndex(existing => existing.id === button.id);
  if (index >= 0) activeProfile.value.buttons.splice(index, 1, button);
  else activeProfile.value.buttons.push(button);
  editorOpen.value = false;
}

function deleteButton() {
  if (!editingButton.value) return;
  activeProfile.value.buttons = activeProfile.value.buttons.filter(button => button.id !== editingButton.value?.id);
  editorOpen.value = false;
}

function sendHotkey(button: HotkeyButton) {
  if (!bluetoothConnected.value) {
    if (!Capacitor.isNativePlatform()) noticeOpen.value = true;
    else $q.notify({ message: bluetoothReady.value ? "Pair this phone with your tablet in Bluetooth settings." : "Connect the tablet first.", icon: "bluetooth_searching" });
    return;
  }
  if (!Capacitor.isNativePlatform()) return;
  if (sequenceInProgress.value) {
    $q.notify({ message: "Wait for the current key sequence to finish.", icon: "keyboard" });
    return;
  }
  void (async () => {
    sequenceInProgress.value = button.mode === "sequence";
    try {
      if (button.mode === "sequence") {
        for (const key of button.keys) {
          await BluetoothHid.sendKeys({ keys: [key] });
          await new Promise(resolve => setTimeout(resolve, 120));
        }
      } else {
        await BluetoothHid.sendKeys({ keys: button.keys });
      }
    } catch (error) {
      $q.notify({ type: "negative", message: error instanceof Error ? error.message : "Could not send this shortcut." });
    } finally {
      sequenceInProgress.value = false;
    }
  })();
}

function activateHotkey(event: MouseEvent, button: HotkeyButton) {
  sendHotkey(button);
  (event.currentTarget as HTMLButtonElement | null)?.blur();
}

function editHotkey(button: HotkeyButton) {
  if (fullscreenMode.value) return;
  openEditor(button);
}

async function toggleBluetooth() {
  if (!Capacitor.isNativePlatform()) {
    noticeOpen.value = true;
    return;
  }
  if (bluetoothBusy.value) return;
  bluetoothBusy.value = true;
  try {
    if (bluetoothConnected.value || bluetoothReady.value) {
      await BluetoothHid.stopHid();
      localStorage.removeItem(bluetoothAutoStartKey);
      bluetoothReady.value = false;
      bluetoothConnected.value = false;
      return;
    }
    const result = await BluetoothHid.startHid();
    bluetoothReady.value = result.ready;
    localStorage.setItem(bluetoothAutoStartKey, "true");
    $q.notify({ type: "positive", message: result.message || "Magic Hotkeys is ready. Pair it from your tablet’s Bluetooth settings." });
  } catch (error) {
    $q.notify({ type: "negative", message: error instanceof Error ? error.message : "Could not start Bluetooth HID." });
  } finally {
    bluetoothBusy.value = false;
  }
}

async function refreshBluetoothStatus(autoRegister = false) {
  if (!Capacitor.isNativePlatform() || bluetoothBusy.value) return;
  try {
    const status = await BluetoothHid.getStatus();
    bluetoothReady.value = status.ready;
    bluetoothConnected.value = status.connected;
    if (autoRegister && localStorage.getItem(bluetoothAutoStartKey) === "true" && !status.ready) {
      bluetoothBusy.value = true;
      try {
        const result = await BluetoothHid.startHid();
        bluetoothReady.value = result.ready;
      } finally {
        bluetoothBusy.value = false;
      }
    }
  } catch {
    bluetoothReady.value = false;
    bluetoothConnected.value = false;
  }
}

function handleVisibilityChange() {
  if (document.visibilityState === "visible") void refreshBluetoothStatus(true);
}

async function setOrientation(orientation: "landscape" | "portrait") {
  appSettings.orientation = orientation;
  if (Capacitor.isNativePlatform()) {
    await BluetoothHid.setOrientation({ orientation }).catch(() => {});
  }
}

function profileFileName() {
  return `${activeProfile.value.name.toLowerCase().replace(/[^a-z0-9]+/g, "-") || "magic-hotkeys"}.json`;
}

async function exportProfile() {
  const content = JSON.stringify(appSettings, null, 2);
  const fileName = profileFileName();
  if (isNativeApp) {
    try {
      const result = await BluetoothHid.exportProfile({ content, fileName });
      if (!result.cancelled) $q.notify({ type: "positive", message: "Backup saved." });
    } catch (error) {
      $q.notify({ type: "negative", message: error instanceof Error ? error.message : "Could not save this backup." });
    }
    return;
  }
  const url = URL.createObjectURL(new Blob([content], { type: "application/json" }));
  const link = document.createElement("a");
  link.href = url;
  link.download = fileName;
  link.click();
  window.setTimeout(() => URL.revokeObjectURL(url), 1000);
}

async function pickProfile() {
  if (!isNativeApp) {
    document.querySelector<HTMLInputElement>(".profile-import input[type=file]")?.click();
    return;
  }
  try {
    const result = await BluetoothHid.importProfile();
    if (!result.cancelled && result.content) await applyImportedProfile(result.content);
  } catch (error) {
    $q.notify({ type: "negative", message: error instanceof Error ? error.message : "Could not open this backup." });
  }
}

async function importProfile(file: File | null) {
  if (!file) return;
  try {
    await applyImportedProfile(await file.text());
  } catch (error) {
    $q.notify({ type: "negative", message: error instanceof Error ? error.message : "Could not import this profile." });
  } finally {
    profileFile.value = null;
  }
}

async function applyImportedProfile(content: string) {
  const imported = JSON.parse(content) as Partial<AppSettings>;
  if (!Array.isArray(imported.profiles) || !imported.profiles.length) throw new Error("This file has no profiles.");
  if (imported.profiles.some(profile => !profile || !Array.isArray(profile.buttons))) throw new Error("This backup contains an invalid profile.");
  Object.assign(appSettings, { ...defaultSettings, ...imported });
  repairSavedLayouts();
  $q.notify({ type: "positive", message: "Profile imported and saved on this device." });
}

let removeBluetoothListener: (() => void) | null = null;
if (Capacitor.isNativePlatform()) {
  void BluetoothHid.addListener("status", status => {
    bluetoothReady.value = status.ready;
    bluetoothConnected.value = status.connected;
  }).then(listener => { removeBluetoothListener = listener.remove; });
}

onMounted(() => {
  repairSavedLayouts();
  if (Capacitor.isNativePlatform()) {
    void setOrientation(appSettings.orientation);
    void refreshBluetoothStatus(true);
    document.addEventListener("visibilitychange", handleVisibilityChange);
  }
});

onUnmounted(() => {
  document.removeEventListener("visibilitychange", handleVisibilityChange);
  removeBluetoothListener?.();
});
</script>

<style scoped>
.magic-page {
  min-height: 100vh;
  min-height: 100dvh;
  padding: max(22px, env(safe-area-inset-top)) max(clamp(18px, 4vw, 58px), env(safe-area-inset-right)) max(36px, env(safe-area-inset-bottom)) max(clamp(18px, 4vw, 58px), env(safe-area-inset-left));
  color: var(--text-color);
  background: var(--main-bg);
  font-family: var(--app-font);
}
.magic-page,
.magic-page :deep(*) { color: var(--text-color) !important; }
.editor-card :deep(*),
.settings-dialog :deep(*),
.notice-card :deep(*) { color: #fff !important; }
.fullscreen-mode {
  position: fixed;
  z-index: 6000;
  inset: 0;
  width: 100vw;
  height: 100vh;
  height: 100dvh;
  min-height: 0;
  overflow: auto;
  box-sizing: border-box;
  padding: max(12px, env(safe-area-inset-top)) max(12px, env(safe-area-inset-right)) max(12px, env(safe-area-inset-bottom)) max(12px, env(safe-area-inset-left));
}
.fullscreen-mode .topbar,
.fullscreen-mode .section-heading,
.fullscreen-mode .side-panel { display: none; }
.fullscreen-mode .workspace,
.fullscreen-mode .pad-area,
.fullscreen-mode .pad-shell { min-height: 0; height: 100%; }
.fullscreen-mode .workspace { display: block; max-width: none; margin: 0; }
.fullscreen-mode .pad-area { display: flex; flex-direction: column; }
.fullscreen-mode .pad-shell { display: flex; flex: 1; flex-direction: column; }
.fullscreen-mode .pad-topline { justify-content: flex-end; min-height: 38px; }
.fullscreen-mode .hotkey-grid {
  flex: 1;
  min-height: 0;
  grid-template-rows: repeat(4, minmax(0, 1fr));
}
.fullscreen-mode .hotkey-button { min-height: 0 !important; }
.fullscreen-mode .hotkey-edit { display: none !important; }
.topbar, .brand, .top-actions, .section-heading, .pad-actions, .pad-topline, .setting-label-row {
  display: flex;
  align-items: center;
}
.topbar { justify-content: space-between; gap: 20px; padding-bottom: 23px; border-bottom: 1px solid #302a34; }
.brand { gap: 12px; }
.brand img { width: 48px; height: 48px; object-fit: cover; border-radius: 13px; }
.brand-title { font-size: 18px; font-weight: 800; letter-spacing: -.02em; }
.brand-subtitle { color: color-mix(in srgb, var(--text-color) 68%, transparent) !important; font-size: 12px; margin-top: 2px; }
.top-actions { gap: 14px; }
.connection-state { display: flex; align-items: center; gap: 8px; color: color-mix(in srgb, var(--text-color) 72%, transparent) !important; font-size: 12px; }
.connection-dot { width: 8px; height: 8px; border-radius: 50%; background: #74707a; }
.connected .connection-dot { background: #26d99c; box-shadow: 0 0 12px #26d99c99; }
.connect-button { background: var(--surface-raised); color: var(--text-color); border: 1px solid color-mix(in srgb, var(--text-color) 18%, transparent); border-radius: 10px; }
.workspace { display: grid; grid-template-columns: minmax(0, 1fr) 285px; gap: 26px; max-width: 1480px; margin: 30px auto 0; }
.section-heading { justify-content: space-between; gap: 18px; margin: 8px 0 22px; }
.section-heading h1 { margin: 4px 0 5px; font-size: clamp(25px, 3vw, 34px); letter-spacing: -.04em; }
.section-heading p { margin: 0; color: color-mix(in srgb, var(--text-color) 72%, transparent) !important; font-size: 13px; }
.eyebrow { color: var(--accent) !important; font-size: 10px; font-weight: 800; letter-spacing: .17em; }
.pad-actions { gap: 5px; }
.add-button { background: var(--accent); color: #21151a !important; font-weight: 750; border-radius: 10px; }
.profile-import { width: 42px; min-height: 42px; overflow: hidden; }
.profile-import :deep(.q-field__control) { min-height: 42px; color: #c4b7c6; }
.pad-shell { border: 1px solid color-mix(in srgb, var(--text-color) 16%, transparent); border-radius: 18px; background: var(--surface-bg); padding: 16px; box-shadow: 0 16px 50px #0003; }
.pad-topline { justify-content: space-between; color: color-mix(in srgb, var(--text-color) 68%, transparent) !important; font-size: 11px; gap: 10px; padding: 0 3px 14px; }
.pad-topline span { display: inline-flex; align-items: center; gap: 5px; }
.orientation-tag { color: color-mix(in srgb, var(--text-color) 72%, transparent) !important; }
.hotkey-grid { min-height: 320px; display: grid; grid-template-columns: repeat(12, minmax(0, 1fr)); grid-template-rows: repeat(4, minmax(76px, 1fr)); gap: 12px; }
.hotkey-button { position: relative; display: flex; flex-direction: column; align-items: flex-start; justify-content: center; padding: 14px 16px; overflow: hidden; color: var(--text-color); background: linear-gradient(145deg, var(--surface-raised), var(--surface-bg)); border: 1px solid color-mix(in srgb, var(--text-color) 19%, transparent); border-radius: 14px; text-align: left; cursor: pointer; transition: transform .16s ease, border-color .16s ease, background .16s ease; }
.hotkey-button { -webkit-tap-highlight-color: transparent; }
.hotkey-button:focus-visible { outline: 2px solid var(--accent); outline-offset: 2px; }
@media (hover: hover) and (pointer: fine) {
  .hotkey-button:hover { transform: translateY(-2px); border-color: var(--accent); background: linear-gradient(145deg, color-mix(in srgb, var(--accent) 22%, var(--surface-raised)), var(--surface-bg)); }
}
.shortcut-label { color: var(--accent) !important; font-size: 13px; font-weight: 750; }
.hotkey-name { margin-top: 7px; font-size: clamp(12px, 1.1vw, 15px); font-weight: 800; letter-spacing: .09em; }
.hotkey-edit { position: absolute; top: 7px; right: 6px; color: var(--accent) !important; opacity: 0; transition: opacity .15s; }
.hotkey-button:hover .hotkey-edit, .hotkey-button:focus-within .hotkey-edit { opacity: 1; }
.empty-pad { grid-column: 1 / -1; grid-row: 1 / -1; display: flex; flex-direction: column; align-items: center; justify-content: center; gap: 10px; border: 1px dashed color-mix(in srgb, var(--text-color) 25%, transparent); color: color-mix(in srgb, var(--text-color) 70%, transparent) !important; border-radius: 14px; }
.pad-footnote { display: flex; align-items: center; gap: 6px; color: color-mix(in srgb, var(--text-color) 60%, transparent) !important; font-size: 11px; padding: 14px 2px 0; }
.side-panel { align-self: start; padding: 19px; border: 1px solid color-mix(in srgb, var(--text-color) 16%, transparent); border-radius: 16px; background: var(--surface-bg); }
.panel-heading h2 { margin: 4px 0 20px; font-size: 19px; }
.setting-block { margin-bottom: 19px; }
.quick-appearance { margin-bottom: 20px; }
.quick-appearance .settings-section-title { margin-bottom: 12px; font-size: 14px; font-weight: 750; }
.theme-color-grid { display: grid; gap: 10px; margin-bottom: 15px; }
.theme-color-setting > label { display: block; margin-bottom: 6px; color: color-mix(in srgb, var(--text-color) 84%, transparent) !important; font-size: 11px; font-weight: 650; }
.quick-appearance .setting-block { margin-bottom: 15px; }
.quick-appearance .setting-block:last-child { margin-bottom: 0; }
.quick-appearance .color-options { gap: 6px; }
.quick-appearance .color-swatch, .quick-appearance .custom-color { flex: 0 0 25px; }
.setting-block > label, .setting-label-row label, .field-label { display: block; margin-bottom: 7px; color: color-mix(in srgb, var(--text-color) 78%, transparent) !important; font-size: 11px; font-weight: 650; }
.setting-label-row { justify-content: space-between; }
.setting-label-row span { font-size: 11px; color: var(--accent) !important; }
.setting-block :deep(.q-field__control) { background: var(--surface-input); border-radius: 9px; }
.color-options { display: flex; align-items: center; gap: 9px; }
.color-swatch, .custom-color { width: 25px; height: 25px; border-radius: 50%; border: 2px solid transparent; cursor: pointer; }
.color-swatch.selected { outline: 2px solid var(--text-color); outline-offset: 2px; }
.custom-color { position: relative; display: grid; place-items: center; border: 1px solid #5b5061; color: #d5cdd8; }
.custom-color input { position: absolute; width: 1px; height: 1px; opacity: 0; }
.orientation-options { display: grid; grid-template-columns: 1fr 1fr; gap: 7px; }
.orientation-options button { display: flex; flex-direction: column; align-items: center; gap: 6px; padding: 11px 5px; border: 1px solid color-mix(in srgb, var(--text-color) 18%, transparent); border-radius: 10px; background: var(--surface-input); color: var(--text-color); font: inherit; font-size: 10px; cursor: pointer; }
.orientation-options button.active { border-color: var(--accent); color: var(--text-color); background: color-mix(in srgb, var(--accent) 14%, var(--surface-input)); }
.orientation-options .q-icon { font-size: 20px; }
.save-note { display: flex; gap: 7px; align-items: center; border-top: 1px solid #38303c; padding-top: 14px; color: #8f8594; font-size: 10px; }
.save-note .q-icon { color: #36d4a0; }
.editor-card, .settings-dialog, .notice-card { width: min(560px, 94vw); padding: 8px; border-radius: 17px; background: #241f29; color: #f8f4f6; }
.editor-heading { display: flex; align-items: flex-start; justify-content: space-between; }
.editor-fields { display: grid; gap: 17px; }
.editor-fields :deep(.q-field__control) { border-radius: 10px; }
.shortcut-selects { display: grid; grid-template-columns: 1fr 1fr; gap: 10px; }
.sequence-builder { display: grid; gap: 10px; }
.sequence-input { display: grid; grid-template-columns: minmax(0, 1fr) auto; align-items: center; gap: 8px; }
.sequence-keys { display: flex; flex-wrap: wrap; gap: 4px; }
.sequence-help { color: #fff; font-size: 12px; }
.shortcut-preview { margin-top: 10px; padding: 10px 12px; color: var(--accent) !important; background: var(--surface-input); border-radius: 9px; font-weight: 800; text-align: center; }
.layout-fields { display: grid; grid-template-columns: repeat(4, 1fr); gap: 9px; }
.editor-actions { align-items: center; }
.settings-dialog, .notice-card { width: min(400px, 92vw); }
.notice-icon { display: grid; place-items: center; width: 45px; height: 45px; border-radius: 13px; background: #32283a; color: var(--accent); font-size: 24px; }
.notice-card p, .settings-dialog p { font-size: 13px; line-height: 1.6; }
.layout-portrait .workspace { grid-template-columns: 1fr; }
.layout-portrait .side-panel { order: -1; }
.layout-portrait .hotkey-grid { min-height: 440px; }
@media (max-width: 760px) {
  .magic-page { padding: max(14px, env(safe-area-inset-top)) max(14px, env(safe-area-inset-right)) max(26px, env(safe-area-inset-bottom)) max(14px, env(safe-area-inset-left)); }
  .topbar { align-items: flex-start; }
  .brand img { width: 40px; height: 40px; }
  .brand-subtitle { display: none; }
  .top-actions { gap: 6px; }
  .connection-state { display: none; }
  .connect-button :deep(.q-btn__content) { font-size: 11px; }
  .workspace { grid-template-columns: 1fr; gap: 16px; margin-top: 20px; }
  .side-panel { order: -1; }
  .section-heading { align-items: flex-start; }
  .section-heading p { max-width: 180px; }
  .pad-topline .orientation-tag { display: none; }
  .hotkey-grid { min-height: 380px; grid-template-rows: repeat(4, minmax(64px, 1fr)); gap: 8px; }
  .hotkey-button { padding: 10px; }
  .shortcut-label { font-size: 10px; }
  .hotkey-name { font-size: 11px; }
  .layout-fields { grid-template-columns: repeat(2, 1fr); }
}
</style>
