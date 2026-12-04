import { CheckCircle2, Smartphone, Layers, FileCode2, GitBranch, Keyboard } from 'lucide-react';
import { useState } from 'react';

type Tab = 'overview' | 'mapping' | 'symbols' | 'files';

interface MappingRow {
  code: string;
  id: string;
  base: string;
  shift: string;
  verified: boolean;
  note?: string;
}

const PROBHAT_BANGLA_MAPPINGS: MappingRow[] = [
  { code: 'KeyQ', id: 'q', base: 'ঙ', shift: 'ং', verified: false, note: 'Under review' },
  { code: 'KeyW', id: 'w', base: 'য', shift: 'য়', verified: false, note: 'Under review' },
  { code: 'KeyE', id: 'e', base: 'ড', shift: 'ঢ', verified: true },
  { code: 'KeyR', id: 'r', base: 'প', shift: 'ফ', verified: true },
  { code: 'KeyT', id: 't', base: 'ট', shift: 'ঠ', verified: true },
  { code: 'KeyY', id: 'y', base: 'চ', shift: 'ছ', verified: true },
  { code: 'KeyU', id: 'u', base: 'জ', shift: 'ঝ', verified: true },
  { code: 'KeyI', id: 'i', base: 'হ', shift: 'ঞ', verified: true },
  { code: 'KeyO', id: 'o', base: 'গ', shift: 'ঘ', verified: true },
  { code: 'KeyP', id: 'p', base: 'ড়', shift: 'ঢ়', verified: false, note: 'Under review' },
  { code: 'KeyA', id: 'a', base: 'ৃ', shift: 'ৎ', verified: true, note: 'Standalone U+09CE on Shift' },
  { code: 'KeyS', id: 's', base: 'ু', shift: 'ূ', verified: true },
  { code: 'KeyD', id: 'd', base: 'ি', shift: 'ী', verified: true },
  { code: 'KeyF', id: 'f', base: 'া', shift: 'অ', verified: false, note: 'Under review' },
  { code: 'KeyG', id: 'g', base: '্', shift: '।', verified: true, note: 'Danda on Shift+G' },
  { code: 'KeyH', id: 'h', base: 'ব', shift: 'ভ', verified: true },
  { code: 'KeyJ', id: 'j', base: 'ক', shift: 'খ', verified: true },
  { code: 'KeyK', id: 'k', base: 'ত', shift: 'থ', verified: true },
  { code: 'KeyL', id: 'l', base: 'দ', shift: 'ধ', verified: true },
  { code: 'KeyZ', id: 'z', base: 'ঁ', shift: 'ঃ', verified: true },
  { code: 'KeyX', id: 'x', base: 'ো', shift: 'ৌ', verified: true, note: 'All 10 kars mapped directly' },
  { code: 'KeyC', id: 'c', base: 'ে', shift: 'ৈ', verified: true },
  { code: 'KeyV', id: 'v', base: 'র', shift: 'ল', verified: true },
  { code: 'KeyB', id: 'b', base: 'ন', shift: 'ণ', verified: true },
  { code: 'KeyN', id: 'n', base: 'স', shift: 'ষ', verified: true },
  { code: 'KeyM', id: 'm', base: 'ম', shift: 'শ', verified: true },
];

const SYMBOL_NORMAL = [
  ['@', '#', '৳', '$', '%', '&', '*', '-', '+', '='],
  ['!', '?', ':', ';', '"', "'", '(', ')', '/'],
  ['\\', '<', '>', '[', ']', '{', '}'],
];

const SYMBOL_SHIFT = [
  ['~', '№', '₹', '€', '‰', '§', '×', '_', '±', '≠'],
  ['¡', '¿', '…', '•', '“', '‘', '«', '»', '÷'],
  ['|', '≤', '≥', '`', '^', '√', '°'],
];

const SYMBOL_CATEGORIES = [
  'Recent',
  'General',
  'বাংলা',
  'লেখা',
  'Math',
  'Greek',
  'Arrows',
  'Currency',
];

const PROJECT_FILES = [
  '.github/workflows/android-debug-apk.yml',
  'settings.gradle.kts',
  'build.gradle.kts',
  'gradle.properties',
  'gradle/wrapper/gradle-wrapper.properties',
  'gradlew',
  'app/build.gradle.kts',
  'app/src/main/AndroidManifest.xml',
  'app/src/main/res/xml/method.xml',
  'app/src/main/java/com/alpha10/probhatferi/data/KeyModel.kt',
  'app/src/main/java/com/alpha10/probhatferi/data/KeyboardSettings.kt',
  'app/src/main/java/com/alpha10/probhatferi/data/ThemeModels.kt',
  'app/src/main/java/com/alpha10/probhatferi/settings/SettingsRepository.kt',
  'app/src/main/java/com/alpha10/probhatferi/clipboard/ClipboardRepository.kt',
  'app/src/main/java/com/alpha10/probhatferi/layout/ProbhatBanglaLayout.kt',
  'app/src/main/java/com/alpha10/probhatferi/layout/EnglishLayout.kt',
  'app/src/main/java/com/alpha10/probhatferi/layout/SymbolLayout.kt',
  'app/src/main/java/com/alpha10/probhatferi/layout/EmojiCatalog.kt',
  'app/src/main/java/com/alpha10/probhatferi/typing/UnicodeComposer.kt',
  'app/src/main/java/com/alpha10/probhatferi/typing/WordSuggestionEngine.kt',
  'app/src/main/java/com/alpha10/probhatferi/typing/InputConnectionHelper.kt',
  'app/src/main/java/com/alpha10/probhatferi/keyboard/FontManager.kt',
  'app/src/main/java/com/alpha10/probhatferi/keyboard/KeyFeedbackController.kt',
  'app/src/main/java/com/alpha10/probhatferi/keyboard/VoiceWaveformView.kt',
  'app/src/main/java/com/alpha10/probhatferi/keyboard/ProbhatKeyboardView.kt',
  'app/src/main/java/com/alpha10/probhatferi/ime/ProbhatFeriImeService.kt',
  'app/src/main/java/com/alpha10/probhatferi/ui/KeyboardPreviewHelper.kt',
  'app/src/main/java/com/alpha10/probhatferi/ui/LearningCenterDialog.kt',
  'app/src/main/java/com/alpha10/probhatferi/ui/DawnProgressView.kt',
  'app/src/main/java/com/alpha10/probhatferi/ui/SunriseCanvasView.kt',
  'app/src/main/java/com/alpha10/probhatferi/ui/SplashActivity.kt',
  'app/src/main/java/com/alpha10/probhatferi/ui/ThemeDialogs.kt',
  'app/src/main/java/com/alpha10/probhatferi/ui/MainActivity.kt',
  'app/src/main/res/layout/activity_splash.xml',
  'app/src/main/res/layout/activity_main.xml',
  'app/src/main/res/layout/page_home.xml',
  'app/src/main/res/layout/page_typing.xml',
  'app/src/main/res/layout/page_appearance.xml',
  'app/src/main/res/layout/page_themes.xml',
  'app/src/main/res/layout/page_more.xml',
  'app/src/test/java/com/alpha10/probhatferi/SymbolLayoutTest.kt',
  'app/src/test/java/com/alpha10/probhatferi/ProbhatBanglaLayoutTest.kt',
];

export default function App() {
  const [tab, setTab] = useState<Tab>('overview');
  const [shiftSym, setShiftSym] = useState(false);

  return (
    <div className="min-h-screen bg-[#1c1e21] text-white font-sans">
      <header className="border-b border-[#33373c] bg-[#2a2d31]">
        <div className="max-w-5xl mx-auto px-4 py-4 flex flex-wrap items-center justify-between gap-3">
          <div className="flex items-center gap-3">
            <div className="w-10 h-10 rounded-xl bg-[#1c1e21] border border-[#22c3e6]/50 flex items-center justify-center text-[#22c3e6]">
              <Keyboard className="w-5 h-5" />
            </div>
            <div>
              <h1 className="text-lg font-semibold tracking-tight">PROBHAT FERI</h1>
              <p className="text-xs text-[#9aa3ad]">
                Independent Bengali &amp; English Android Keyboard (IME) · com.alpha10.probhatferi
              </p>
            </div>
          </div>
          <span className="text-xs px-2.5 py-1 rounded-md bg-[#22c3e6]/15 text-[#22c3e6] border border-[#22c3e6]/30">
            com.alpha10.probhatferi · GitHub Actions Signed APK
          </span>
        </div>
      </header>

      <nav className="border-b border-[#33373c] bg-[#24272b]">
        <div className="max-w-5xl mx-auto px-4 flex gap-2 overflow-x-auto py-2">
          {(
            [
              ['overview', 'Architecture & CI'],
              ['mapping', 'PROBHAT FERI Bangla Layout'],
              ['symbols', 'Symbols & 8 Categories'],
              ['files', 'Android Project Tree'],
            ] as const
          ).map(([id, label]) => (
            <button
              key={id}
              onClick={() => setTab(id)}
              className={`px-3.5 py-1.5 rounded-lg text-sm transition-colors cursor-pointer whitespace-nowrap ${
                tab === id
                  ? 'bg-[#2f7bf5] text-white font-medium'
                  : 'text-[#9aa3ad] hover:bg-[#33373c] hover:text-white'
              }`}
            >
              {label}
            </button>
          ))}
        </div>
      </nav>

      <main className="max-w-5xl mx-auto px-4 py-6 space-y-6">
        {tab === 'overview' && (
          <div className="grid md:grid-cols-2 gap-4">
            <div className="bg-[#2a2d31] border border-[#3d4147] rounded-xl p-5 space-y-3">
              <div className="flex items-center gap-2 text-[#22c3e6] font-medium">
                <Smartphone className="w-4 h-4" />
                <span>5-Page Settings &amp; Android IME</span>
              </div>
              <ul className="text-sm text-[#cfd4da] space-y-2">
                <li className="flex items-start gap-2">
                  <CheckCircle2 className="w-4 h-4 text-emerald-400 shrink-0 mt-0.5" />
                  <span>
                    <strong>5-Tab Navigation:</strong> Home (Live Status, Preview &amp; Learning Center), Typing (Gestures, Voice &amp; Language), Appearance (Dimensions, Typography &amp; Key Style), Themes (Preset Library &amp; Custom Builder), and More (Symbols, Clipboard &amp; Resets).
                  </span>
                </li>
                <li className="flex items-start gap-2">
                  <CheckCircle2 className="w-4 h-4 text-emerald-400 shrink-0 mt-0.5" />
                  <span>
                    <strong>Main Toolbar &amp; Voice Waveform:</strong> Settings, Theme Toggle, Emoji, Live RMS Waveform Voice Mic, Clipboard, and Reset-to-Keyboard with mutually-exclusive highlight and auto-stop on tool switch.
                  </span>
                </li>
                <li className="flex items-start gap-2">
                  <CheckCircle2 className="w-4 h-4 text-emerald-400 shrink-0 mt-0.5" />
                  <span>
                    <strong>Custom Theme Studio &amp; Typography:</strong> Per-script font routing &amp; weights, gallery image background with blur/brightness/overlay/transparency, and full color customization.
                  </span>
                </li>
                <li className="flex items-start gap-2">
                  <CheckCircle2 className="w-4 h-4 text-emerald-400 shrink-0 mt-0.5" />
                  <span>
                    <strong>Bengali Composition &amp; Smart Punctuation:</strong> Pre-kar + hasanta + kar (e.g. ক+ি+্+ো → কিও), clean secondary-key long-press popup, and trailing-space-aware punctuation.
                  </span>
                </li>
              </ul>
            </div>

            <div className="bg-[#2a2d31] border border-[#3d4147] rounded-xl p-5 space-y-3">
              <div className="flex items-center gap-2 text-[#22c3e6] font-medium">
                <GitBranch className="w-4 h-4" />
                <span>GitHub Actions APK Pipeline</span>
              </div>
              <p className="text-sm text-[#cfd4da]">
                Push this repository to GitHub to run <code>.github/workflows/android-debug-apk.yml</code>:
              </p>
              <ol className="text-sm text-[#9aa3ad] space-y-1.5 list-decimal list-inside">
                <li>JDK 17 (Temurin) + Android SDK (Platform 34) + Gradle 8.7</li>
                <li>
                  Decodes <code>ANDROID_KEYSTORE_BASE64</code> with <code>KEYSTORE_PASSWORD</code>,{' '}
                  <code>KEY_ALIAS</code> &amp; <code>KEY_PASSWORD</code> when configured
                </li>
                <li>Runs <code>./gradlew testDebugUnitTest</code></li>
                <li>
                  Builds signed <code>app-debug.apk</code> and <code>app-release.apk</code> for seamless updates
                </li>
              </ol>
            </div>
          </div>
        )}

        {tab === 'mapping' && (
          <div className="bg-[#2a2d31] border border-[#3d4147] rounded-xl overflow-hidden">
            <div className="p-4 border-b border-[#3d4147] flex items-center justify-between">
              <div className="flex items-center gap-2 text-sm font-medium">
                <Layers className="w-4 h-4 text-[#22c3e6]" />
                <span>PROBHAT FERI Bengali Key Mapping (26 Alpha Keys)</span>
              </div>
              <span className="text-xs text-[#9aa3ad]">Tap = Base · Hold = Direct Shift</span>
            </div>
            <div className="overflow-x-auto">
              <table className="w-full text-sm text-left">
                <thead className="bg-[#33373c] text-[#9aa3ad] text-xs uppercase">
                  <tr>
                    <th className="px-4 py-2.5">Code</th>
                    <th className="px-4 py-2.5">Base</th>
                    <th className="px-4 py-2.5">Shift</th>
                    <th className="px-4 py-2.5">Status</th>
                    <th className="px-4 py-2.5">Notes</th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-[#33373c]">
                  {PROBHAT_BANGLA_MAPPINGS.map((row) => (
                    <tr key={row.code} className="hover:bg-[#33373c]/40">
                      <td className="px-4 py-2 font-mono text-xs text-[#22c3e6]">{row.code}</td>
                      <td className="px-4 py-2 text-base">{row.base}</td>
                      <td className="px-4 py-2 text-base">{row.shift}</td>
                      <td className="px-4 py-2">
                        {row.verified ? (
                          <span className="text-xs text-emerald-400">Verified</span>
                        ) : (
                          <span className="text-xs text-amber-400 font-medium">Review</span>
                        )}
                      </td>
                      <td className="px-4 py-2 text-xs text-[#9aa3ad]">{row.note ?? '—'}</td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          </div>
        )}

        {tab === 'symbols' && (
          <div className="bg-[#2a2d31] border border-[#3d4147] rounded-xl p-5 space-y-4">
            <div className="flex flex-wrap items-center justify-between gap-2">
              <div>
                <h2 className="text-base font-medium">Symbol Mode Categories &amp; General Layer (10 / 9 / 7)</h2>
                <div className="flex flex-wrap gap-1.5 mt-2">
                  {SYMBOL_CATEGORIES.map((cat) => (
                    <span
                      key={cat}
                      className="px-2.5 py-1 rounded-md bg-[#33373c] text-xs text-[#cfd4da]"
                    >
                      {cat}
                    </span>
                  ))}
                </div>
              </div>
              <button
                onClick={() => setShiftSym(!shiftSym)}
                className={`px-3 py-1.5 rounded-lg text-xs font-medium cursor-pointer ${
                  shiftSym ? 'bg-[#2f7bf5] text-white' : 'bg-[#3d4147] text-[#cfd4da]'
                }`}
              >
                {shiftSym ? 'Showing: Shift Layer' : 'Showing: Normal Layer'}
              </button>
            </div>
            <div className="space-y-2 max-w-xl mx-auto">
              {(shiftSym ? SYMBOL_SHIFT : SYMBOL_NORMAL).map((row, ri) => (
                <div key={ri} className={`flex gap-1.5 ${ri === 1 ? 'px-5' : ri === 2 ? 'px-12' : ''}`}>
                  {row.map((sym, ci) => {
                    const opp = (shiftSym ? SYMBOL_NORMAL : SYMBOL_SHIFT)[ri][ci];
                    return (
                      <div
                        key={sym}
                        className="flex-1 h-12 rounded-lg bg-[#3d4147] flex items-center justify-center relative text-lg"
                      >
                        <span>{sym}</span>
                        <span className="absolute top-0.5 right-1.5 text-[10px] text-[#9aa3ad]">
                          {opp}
                        </span>
                      </div>
                    );
                  })}
                </div>
              ))}
            </div>
          </div>
        )}

        {tab === 'files' && (
          <div className="bg-[#2a2d31] border border-[#3d4147] rounded-xl p-5 space-y-3">
            <div className="flex items-center gap-2 text-sm font-medium text-[#22c3e6]">
              <FileCode2 className="w-4 h-4" />
              <span>PROBHAT FERI Android Source Files</span>
            </div>
            <div className="grid sm:grid-cols-2 gap-2">
              {PROJECT_FILES.map((file) => (
                <div
                  key={file}
                  className="px-3 py-2 rounded-lg bg-[#1c1e21] border border-[#33373c] font-mono text-xs text-[#cfd4da]"
                >
                  {file}
                </div>
              ))}
            </div>
          </div>
        )}
      </main>
    </div>
  );
}
