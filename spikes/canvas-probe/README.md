# Canvas probe

A throwaway test that answers one question: can an extension read Canvas through your existing login? The real extension depends on the answer. Delete this folder once it is known.

1. Open `chrome://extensions` (or `edge://extensions`) and turn on **Developer mode**.
2. Choose **Load unpacked** and pick this folder, `spikes/canvas-probe`.
3. Log in to Canvas. While looking at it, click the **Canvas probe** icon. It may be under the puzzle piece in the toolbar.
4. Choose **Run the test** and allow access when the browser asks.
5. Choose **Copy report**.

It only sends read requests, stores nothing, and sends nothing to anyone. The report has no class names, file names or personal details, but it does show how many classes you have and what each contains.

Remove the extension when you are done.
