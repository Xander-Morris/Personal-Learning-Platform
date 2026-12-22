# 7. Run the model on this computer

**Status:** in use.

## Problem

Finding topics and writing explanations needs a language model. This is a personal project that must cost nothing to run.

## Options

| Option | For | Against |
|---|---|---|
| Claude API | Best results | Charges for use |
| An existing Claude plan, through scripts | Better results than a small model | Uses up limits needed for other work, and the rules for scripts have changed before |
| **A free model through Ollama** | Free, private, and works offline | Makes more mistakes, is slower, and needs this computer's graphics card |

## Choice

[Ollama](https://ollama.com) runs `gemma4:12b-it-qat`. In a trial on two real classes, 13 of 15 sampled topics were confirmed right, at about 6 seconds per piece of text.

The backend does all the work with the model, behind one small interface, `LocalModel`. Tests use a stand-in. Changing the model is one setting. Using an online service would take one new class.

## Cost

- The first read of two classes takes about an hour. Pausing is always possible.
- The model's window is set to 8,192 tokens. Without that setting, Ollama silently cuts long text off on many graphics cards. Text is therefore split into pieces of at most 12,000 characters.
- Hosting the site elsewhere would need a computer with a graphics card there, or another choice here.
