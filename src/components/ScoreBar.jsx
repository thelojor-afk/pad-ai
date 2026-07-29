// Horizontal score bar: white fills from left, black from right.
// Rotated from the original vertical version (which sat beside the board,
// permanently eating ~40px of horizontal width) to sit ABOVE the board
// instead -- same fill logic, just swapped axes, so the board gets full
// width back on a phone screen.
// evalCp: centipawn score from white's perspective
// mateIn: null or integer (positive = white mating, negative = black mating;
//         can also legitimately be 0 for an already-checkmated position)

function cpToPercent(cp) {
  if (cp === null || cp === undefined) return 50
  // Sigmoid-like: 50% at 0, approaches 0/100 at ±1000cp
  const clamped = Math.max(-1000, Math.min(1000, cp))
  return 50 + 50 * (clamped / 1000) * (2 - Math.abs(clamped) / 1000)
}

export default function ScoreBar({ evalCp, evalType, mateIn, gameOverResult }) {
  const isMate = evalType === 'mate'

  let whitePct
  if (gameOverResult) {
    // Fully filled toward whoever actually won -- 100/0, not the 98/2
    // near-mate split used for an in-progress mating sequence. A draw
    // (including stalemate) splits evenly since neither side "won" the bar.
    whitePct = gameOverResult === '1-0' ? 100 : gameOverResult === '0-1' ? 0 : 50
  } else if (isMate) {
    // Use evalCp's sign, not mateIn's. evalCp is always a clean ±10000 for
    // a mate eval and is never itself 0 -- whereas mateIn CAN legitimately
    // be 0 (an already-checkmated position), and plain 0 has no sign to
    // compare against, which is what made the bar always default to
    // "black winning" on a white checkmate.
    whitePct = evalCp > 0 ? 98 : 2
  } else {
    whitePct = cpToPercent(evalCp)
  }

  const blackPct = 100 - whitePct
  // Keep the label fully inside the track even at extreme (near-98/2) splits.
  const labelLeft = Math.min(92, Math.max(8, whitePct))

  let label
  if (gameOverResult) {
    label = gameOverResult
  } else if (isMate) {
    label = `M${Math.abs(mateIn)}`
  } else if (evalCp === null || evalCp === undefined) {
    label = '0.0'
  } else {
    const absVal = Math.abs(evalCp) / 100
    const digits = absVal >= 10 ? absVal.toFixed(0) : absVal.toFixed(1)
    label = evalCp > 0 ? `+${digits}` : evalCp < 0 ? `-${digits}` : digits
  }

  return (
    <div className="flex items-center gap-1.5 w-full select-none">
      {/* W label */}
      <span className="text-[8px] text-[#F5F0E8] font-medium flex-shrink-0">W</span>

      <div className="relative flex-1 h-3.5 rounded-full overflow-hidden border border-[#333] shadow-[inset_0_1px_3px_rgba(0,0,0,0.5)]">
        {/* White section (left) -- deliberately lighter than the black
            section so the split reads clearly even at a glance. */}
        <div
          className="score-fill absolute top-0 bottom-0 left-0 bg-[#F5F0E8]"
          style={{ width: `${whitePct}%` }}
        />
        {/* Black section (right) -- deliberately darker than the page/
            container background (#1A1A1A) so it actually reads as a
            filled section instead of blending invisibly into the
            surrounding UI. */}
        <div
          className="score-fill absolute top-0 bottom-0 right-0 bg-[#0A0A0A]"
          style={{ width: `${blackPct}%` }}
        />
        {/* Crisp divider right at the white/black boundary */}
        <div
          className="score-fill absolute top-0 bottom-0 w-[2px] bg-[#C8A96E]"
          style={{ left: `${whitePct}%`, transform: 'translateX(-50%)' }}
        />

        {/* Score label in its own pill -- always legible regardless of
            whether it lands over the black or white section. */}
        <div
          className="score-fill absolute top-1/2 px-1.5 py-0.5 rounded-full
                      bg-[#C8A96E] text-[#1A1A1A] text-[9px] font-bold
                      shadow-md whitespace-nowrap"
          style={{ left: `${labelLeft}%`, transform: 'translate(-50%, -50%)' }}
        >
          {label}
        </div>
      </div>

      {/* B label */}
      <span className="text-[8px] text-[#8A8A8A] flex-shrink-0">B</span>
    </div>
  )
}