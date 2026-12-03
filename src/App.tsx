import { CheckCircle2, AlertTriangle, Smartphone, Layers, FileCode2, GitBranch, Keyboard } from 'lucide-react';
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

const BIJOY_MAPPINGS: MappingRow[] = [
  { code: 'KeyQ', id: 'q', base: 'ঙ', shift: 'ং', verified: false, note: 'Unverified in draft (v:false)' },
  { code: 'KeyW', id: 'w', base: 'য', shift: 'য়', verified: false, note: 'Unverified in draft (v:false)' },
  { code: 'KeyE', id: 'e', base: 'ড', shift: 'ঢ', verified: true },
  { code: 'KeyR', id: 'r', base: 'প', shift: 'ফ', verified: true },
  { code: 'KeyT', id: 't', base: 'ট', shift: 'ঠ', verified: true },
  { code: 'KeyY', id: 'y', base: 'চ', shift: 'ছ', verified: true },
  { code: 'KeyU', id: 'u', base: 'জ', shift: 'ঝ', verified: true, note: 'LP: জ্ঞ' },
  { code: 'KeyI', id: 'i', base: 'হ', shift: 'ঞ', verified: true },
  { code: 'KeyO', id: 'o', base: 'গ', shift: 'ঘ', verified: true },
  { code: 'KeyP', id: 'p', base: 'ড়', shift: 'ঢ়', verified: false, note: 'Unverified in draft (v:false)' },
  { code: 'KeyA', id: 'a', base: 'ৃ', shift: 'ৎ', verified: true, note: 'Special mod: ৎ standalone U+09CE' },
  { code: 'KeyS', id: 's', base: 'ু', shift: 'ূ', verified: true },
  { code: 'KeyD', id: 'd', base: 'ি', shift: 'ী', verified: true },
  { code: 'KeyF', id: 'f', base: 'া', shift: 'অ', verified: false, note: 'Unverified অ + provisional vowel LP' },
  { code: 'KeyG', id: 'g', base: '্', shift: '।', verified: true, note: 'Special mod: Danda stays Shift+G' },
  { code: 'KeyH', id: 'h', base: 'ব', shift: 'ভ', verified: true },
  { code: 'KeyJ', id: 'j', base: 'ক', shift: 'খ', verified: true, note: 'LP: ক্ষ' },
  { code: 'KeyK', id: 'k', base: 'ত', shift: 'থ', verified: true, note: 'Special mod: ত / Shift+থ' },
  { code: 'KeyL', id: 'l', base: 'দ', shift: 'ধ', verified: true },
  { code: 'KeyZ', id: 'z', base: 'ঁ', shift: 'ঃ', verified: true, note: 'Special mod: ঁ / ঃ' },
  { code: 'KeyX', id: 'x', base: 'ও', shift: 'ৗ', verified: false, note: 'Unverified in draft (v:false)' },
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
  'app/src/main/java/com/probhatferi/ime/data/KeyModel.kt',
  'app/src/main/java/com/probhatferi/ime/data/KeyboardSettings.kt',
  'app/src/main/java/com/probhatferi/ime/settings/SettingsRepository.kt',
  'app/src/main/java/com/probhatferi/ime/layout/Bijoy52Mapping.kt',
  'app/src/main/java/com/probhatferi/ime/layout/EnglishLayout.kt',
  'app/src/main/java/com/probhatferi/ime/layout/SymbolLayout.kt',
  'app/src/main/java/com/probhatferi/ime/typing/UnicodeComposer.kt',
  'app/src/main/java/com/probhatferi/ime/typing/InputConnectionHelper.kt',
  'app/src/main/java/com/probhatferi/ime/keyboard/ProbhatKeyboardView.kt',
  'app/src/main/java/com/probhatferi/ime/ime/ProbhatFeriImeService.kt',
  'app/src/main/java/com/probhatferi/ime/ui/MainActivity.kt',
  'app/src/test/java/com/probhatferi/ime/SymbolLayoutTest.kt',
  'app/src/test/java/com/probhatferi/ime/Bijoy52MappingTest.kt',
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
              <h1 className="text-lg font-semibold tracking-tight">প্রভাত ফেরী — PROBHAT FERI</h1>
              <p className="text-xs text-[#9aa3ad]">
                Native Android IME (Kotlin · InputMethodService · Bijoy 52) — Phase 1 Foundation
              </p>
            </div>
          </div>
          <span className="text-xs px-2.5 py-1 rounded-md bg-[#22c3e6]/15 text-[#22c3e6] border border-[#22c3e6]/30">
            Phase 1 Ready for GitHub Actions APK Build
          </span>
        </div>
      </header>

      <nav className="border-b border-[#33373c] bg-[#24272b]">
        <div className="max-w-5xl mx-auto px-4 flex gap-2 overflow-x-auto py-2">
          {(
            [
              ['overview', 'Architecture & CI'],
              ['mapping', 'Bijoy 52 Audit'],
              ['symbols', 'Approved Symbols (10/9/7)'],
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
                <span>Native Android IME Architecture</span>
              </div>
              <ul className="text-sm text-[#cfd4da] space-y-2">
                <li className="flex items-start gap-2">
                  <CheckCircle2 className="w-4 h-4 text-emerald-400 shrink-0 mt-0.5" />
                  <span>
                    Real <code>InputMethodService</code> (<code>ProbhatFeriImeService</code>) with{' '}
                    <code>BIND_INPUT_METHOD</code> and <code>bn_BD</code> / <code>en_US</code> subtypes.
                  </span>
                </li>
                <li className="flex items-start gap-2">
                  <CheckCircle2 className="w-4 h-4 text-emerald-400 shrink-0 mt-0.5" />
                  <span>
                    No Word Suggestion / Auto-Correction bar; clean Vector Drawable toolbar (zero emoji UI icons).
                  </span>
                </li>
                <li className="flex items-start gap-2">
                  <CheckCircle2 className="w-4 h-4 text-emerald-400 shrink-0 mt-0.5" />
                  <span>
                    Long-press popup (default 380 ms, configurable 200–600 ms via Jetpack DataStore) with no mandatory swipe.
                  </span>
                </li>
                <li className="flex items-start gap-2">
                  <CheckCircle2 className="w-4 h-4 text-emerald-400 shrink-0 mt-0.5" />
                  <span>
                    Setup launcher (<code>MainActivity</code>) with Android IME enable/select shortcuts, test input, and live settings.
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
                Push this repository to GitHub to trigger <code>.github/workflows/android-debug-apk.yml</code>:
              </p>
              <ol className="text-sm text-[#9aa3ad] space-y-1.5 list-decimal list-inside">
                <li>JDK 17 (Temurin) + Android SDK + Gradle 8.7 setup</li>
                <li>
                  Decodes <code>ANDROID_KEYSTORE_BASE64</code> with <code>KEYSTORE_PASSWORD</code>,{' '}
                  <code>KEY_ALIAS</code> &amp; <code>KEY_PASSWORD</code> when configured
                </li>
                <li>Runs <code>./gradlew testDebugUnitTest</code></li>
                <li>
                  Builds signed <code>app-debug.apk</code> and <code>app-release.apk</code> so updates install seamlessly
                </li>
              </ol>
            </div>

            <div className="md:col-span-2 bg-[#2a2d31] border border-amber-500/40 rounded-xl p-5 space-y-2">
              <div className="flex items-center gap-2 text-amber-400 font-medium">
                <AlertTriangle className="w-4 h-4" />
                <span>Items Flagged for Verification Before Phase 2 Finalization</span>
              </div>
              <p className="text-sm text-[#cfd4da]">
                These items from the HTML prototype were explicitly marked unverified (<code>v: false</code>) and preserved without guessing:
                <strong> KeyQ Shift (ং)</strong>, <strong>KeyW Shift (য়)</strong>, <strong>KeyP (ড় / ঢ়)</strong>, <strong>KeyF Shift (অ + provisional vowel LP)</strong>, <strong>KeyX (ও / ৗ)</strong>, Bangla Number-row Shift symbols, and physical keyboard Bangla punctuation keys.
              </p>
            </div>
          </div>
        )}

        {tab === 'mapping' && (
          <div className="bg-[#2a2d31] border border-[#3d4147] rounded-xl overflow-hidden">
            <div className="p-4 border-b border-[#3d4147] flex items-center justify-between">
              <div className="flex items-center gap-2 text-sm font-medium">
                <Layers className="w-4 h-4 text-[#22c3e6]" />
                <span>Bijoy 52 + Special Modifications (26 Alpha Keys)</span>
              </div>
              <span className="text-xs text-[#9aa3ad]">21 verified · 5 flagged for review</span>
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
                  {BIJOY_MAPPINGS.map((row) => (
                    <tr key={row.code} className="hover:bg-[#33373c]/40">
                      <td className="px-4 py-2 font-mono text-xs text-[#22c3e6]">{row.code}</td>
                      <td className="px-4 py-2 text-base">{row.base}</td>
                      <td className="px-4 py-2 text-base">{row.shift}</td>
                      <td className="px-4 py-2">
                        {row.verified ? (
                          <span className="text-xs text-emerald-400">Verified</span>
                        ) : (
                          <span className="text-xs text-amber-400 font-medium">UNVERIFIED</span>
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
            <div className="flex items-center justify-between">
              <div>
                <h2 className="text-base font-medium">Approved Symbol Layout (10 / 9 / 7 Keys)</h2>
                <p className="text-xs text-[#9aa3ad]">
                  Identical alignment between Normal and Shift layers (` next to ^ under [ and ]).
                </p>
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
              <span>Phase 1 Android Native Source Files</span>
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
