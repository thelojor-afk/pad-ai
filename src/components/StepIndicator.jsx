const STEPS = [
  { id: 1, label: 'Upload' },
  { id: 2, label: 'Grid' },
  { id: 3, label: 'Editor' },
  { id: 4, label: 'Final Setup' },
  { id: 5, label: 'Analysis' },
]

// Compact horizontal top bar -- replaces the old fixed-width vertical
// sidebar, which permanently ate ~80px of a phone's ~360-400px portrait
// width (20%+ of the screen) before the board ever got a pixel. This
// version is a single thin row (~44px tall) so the board/content below
// gets nearly full width and nearly full height back.
//
// availableSteps: ids the user can actually jump to right now.
// onStepClick: called with a step id when an available, non-active dot is clicked.
export default function StepIndicator({ currentStep, availableSteps = [], onStepClick }) {
  return (
    <div className="flex items-center gap-1 px-3 py-2 border-b border-[#242424] overflow-x-auto flex-shrink-0">
      <span className="font-display text-[#C8A96E] text-base font-semibold mr-2 flex-shrink-0">♛</span>

      {STEPS.map((step, i) => {
        const available = availableSteps.includes(step.id)
        const active    = currentStep === step.id
        const done      = available && step.id < currentStep
        const clickable = available && !active && !!onStepClick

        return (
          <div key={step.id} className="flex items-center flex-shrink-0">
            <button
              type="button"
              onClick={() => clickable && onStepClick(step.id)}
              disabled={!clickable}
              title={clickable ? `Go to ${step.label}` : undefined}
              className={`flex items-center gap-1.5 px-2 py-1 rounded-full ${
                clickable ? 'cursor-pointer active:scale-95' : 'cursor-default'
              }`}
              style={{ transition: 'transform 0.1s' }}
            >
              <span className={`step-dot ${active ? 'active' : done ? 'done' : ''}`} />
              <span className={`text-[10px] uppercase tracking-wider whitespace-nowrap ${
                active ? 'text-[#6B9E6B]' : done ? 'text-[#C8A96E]' : 'text-[#555]'
              }`}>
                {step.label}
              </span>
            </button>
            {i < STEPS.length - 1 && (
              <div className={`w-4 h-px transition-colors flex-shrink-0 ${
                done ? 'bg-[#C8A96E]' : 'bg-[#2a2a2a]'
              }`} />
            )}
          </div>
        )
      })}
    </div>
  )
}