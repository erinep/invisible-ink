# Paragraph and correction decisions

## What the current model can safely know

Raw ink stores points, pressure, times and a text insertion anchor for each group.
Recognized passages retain date ranges, but there is no persisted word-to-stroke
alignment. Recognition currently returns candidate text for a batch. That is not
enough evidence to identify which existing word a crossing stroke should delete.
The writer can also put new ink at any caret, not just append at the end.

## Paragraphs

Do not treat a pause, wrapping onto another line, or a large gap as a paragraph.
All three happen in ordinary writing, and the user explicitly writes sprawling,
messy notes. A gap in the physical writing area also does not reliably correspond
to an insertion boundary inside previously recognized text.

Keep the deliberate paragraph action and make it reversible through shared history.
Earlier ink at the current insertion anchor belongs before the break; subsequent
ink belongs after it. Keep the paragraph number and visible paragraph mark in the
Write excerpt as immediate feedback. Read supplies the full surrounding context for
placing an insertion point or deleting an unwanted break.

A later optional suggestion could ask “Start a new paragraph?” after a clear layout
cue. It must be dismissible, must show its insertion location, and cannot commit a
break without the writer's action. This needs real Tab S7+ samples before a threshold
would be credible. No automatic inference is enabled in this foundation pass.

## Crossing out words

A horizontal stroke can be punctuation, a letter component, an underline or a
strike-through. Removing strokes by geometry alone would risk deleting real ink.
Even detecting a strike-through does not identify an existing text span after ink
has faded and recognition has inserted or normalized spaces.

The safe current correction path is Undo (reject the last recognition and recover
its ink), or select the text in Read and correct it. Undo also reverses individual
strokes, so an immediately unwanted crossing stroke can be removed before recognition.
History is retained during this app session, not after the process is restarted.

A later explicit correction tool should select a word/ink region, show exactly what
will be removed, offer a candidate replacement and commit one undoable edit. It
needs a verified mapping between displayed words and their source strokes, or an
explicit user-selected text range. Do not infer deletion from an uncertain scribble.
No new strike-through gesture is enabled in this pass; this limitation remains real.

## Spelling

Keep spelling suggestions distinct from applying a replacement. The writer chooses
whether a word is unusual, intentionally spelled, or a typo. A replacement must be
an ordinary undoable text edit. Do not add automatic rewriting or a cloud service.
Native keyboard suggestions vary by the user's keyboard; no custom spellchecker
has been added or claimed by this design review.
