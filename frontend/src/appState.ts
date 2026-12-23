let confirmUnsavedExit: () => boolean = () => true
let hasUnsavedEdits: () => boolean = () => false

export function setUnsavedExitGuard(guard: () => boolean) {
  confirmUnsavedExit = guard
  return () => {
    if (confirmUnsavedExit === guard) confirmUnsavedExit = () => true
  }
}

export function mayLeaveBlog() {
  return confirmUnsavedExit()
}

/** The open post reports whether it holds edits that were not saved (the sidebar asks before switching posts). */
export function setUnsavedChecker(check: () => boolean) {
  hasUnsavedEdits = check
  return () => {
    if (hasUnsavedEdits === check) hasUnsavedEdits = () => false
  }
}

/** True when nothing would be lost, or the user agreed to discard the unsaved edits. */
export function mayDiscardEdits(message: string, confirm: (message: string) => boolean = (text) => window.confirm(text)) {
  return !hasUnsavedEdits() || confirm(message)
}
