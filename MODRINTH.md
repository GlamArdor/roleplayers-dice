# Roleplayer's Dice

**Your roleplay server prints `[13 out of 20]` in the chat. This mod holds that line back, throws a die for it, and lets the line through once the die has landed on the thirteen.**

> ![a twenty sided die glowing gold on a critical success, the verdict written under it](https://cdn.modrinth.com/data/VBoDXHjC/images/896a7e23f989a88916a92644eda5896bbdaced1f.png)

Client side only. The server is never told the mod exists, needs no plugin, and nothing about the roll changes – the number was decided the moment the command was sent. The mod only refuses to spoil it.

---

## How a roll goes

You type `/dice 20 strength of the blow`. The command goes to the server untouched; the mod merely notes that it went, and out of what.

The server answers with something like `Eliandrelle von Silverheim strength of the blow [13 out of 20]`. That line does not reach the chat. Instead:

**A die appears** in the middle of the screen, your name and what you are rolling for above it. It does not hang there like a picture: it turns slowly, shivers, hops every couple of seconds and lands with a rattle – and the longer it is ignored, the more impatient it gets. A ring closes around it, because nothing waits forever.

> ![a die waiting to be thrown over a roleplay conversation in the chat](https://cdn.modrinth.com/data/VBoDXHjC/images/753ea687f89631b4ade9f2df2eb497c5433ef201.png)

**You throw it.** Click and it goes. Or **hold** the button and the die is in your hand: the camera freezes, a pointer appears, and the die follows it a moment late – that lag is the weight of the thing. It leans into the drag as it comes, tips over the way it is being hauled, and rocks back when you stop dead. Let go and it flies where the hand was going, as hard as the hand was going. The camera never moves, so from the outside a player throwing a die stands still instead of jerking their head at nothing.

**It lands where you threw it.** A knock, and the number, large, on the face. Then it holds still long enough to be read, walks back to the middle, and only then does everything else arrive at once – the colour, the glow, the sound and the words: **critical failure / failure / success / critical success**, and `13 out of 20` beneath.

**Then it fades**, and the line it was standing in for goes into the chat exactly as the server wrote it, colours, hovers, clickable pieces and all.

> ![a six sided die tumbling in mid air, pips on three faces at once](https://cdn.modrinth.com/data/VBoDXHjC/images/3a8c410b64d79ff4a86473ff0ffdf793bc390b3e.png)

## The number is the server's number

The die tumbles about a random axis and is guided onto its face over the last third of the throw, so it lands on precisely what the server rolled – upright, square to the camera, rather than at whatever angle it happened to stop at.

The faces carry different numbers, like a real die: drawn without repeats, and the number that came up is swapped onto the winning face rather than written over it. Roll `d100` on a twenty-sided body and it carries twenty different numbers out of the hundred. A six-sided die shows pips, not digits, unless you would rather it did not.

## Everyone's die is their own colour

Each player's die takes its colour from their UUID – the same colour [Voice Subtitles](https://modrinth.com/mod/voice-subtitles) gives their speech. Whoever speaks in pale green throws pale green dice, and in a square where ten people are rolling that is clearer than any heading.

> ![somebody else's roll, small and off to the side of the screen](https://cdn.modrinth.com/data/VBoDXHjC/images/2783cb77f0780139cf4b1e0882500fd63eb04cbf.png)

Other people's rolls come up small and out of the way by default: a little die by the edge, no dimming, no waiting to be clicked – it is not yours to throw. Turn that off and their rolls play out full size like your own.

## Getting out of one

**Escape** puts the die away and prints the result at once, without opening the game menu. **Taking damage** does the same, immediately: a die in the middle of a dimmed screen is far too good a cover for whoever just walked up behind you.

And nothing is ever lost. A die nobody clicks throws itself on a timeout, a roll that cannot be shown is released on the spot, and everything still held is printed when you leave the server.

## Fitting it to your server

> ![the settings screen, transparent, with a die throwing itself behind it](https://cdn.modrinth.com/data/VBoDXHjC/images/87ef68bf36919033617f149f8ab52370113f0d98.png)

The pattern the mod reads, the command names it watches, the shapes, the sizes, the sounds, the colours and every timing are in the settings – under [Mod Menu](https://modrinth.com/mod/modmenu) with [Cloth Config](https://modrinth.com/mod/cloth-config), or through a screen of the mod's own if you have neither.

Out of the box it reads `[13 out of 20]`, `[13 of 20]` and `[13/20]`, and answers to `/dice`, `/roll` and their Russian equivalents. It understands `/dice 20`, `/dice d20` and `/dice 2d6` alike.

`/rpdice demo` throws a die that answers to nothing, so you can set the sliders against the thing they describe.

### Teaching it how your server writes a roll

Every plugin words it differently, so the line the mod looks for is a setting: **Result pattern**, a regular expression with **two capture groups – the number that came up first, the size of the die second**. That is the whole contract. The default is

```
\[\s*(-?\d+)\s*(?:из|out\s+of|of|/)\s*(-?\d+)\s*]
```

and here is what to write when your server does something else:

| The server prints | Pattern |
| --- | --- |
| `Kara persuasion [13 out of 20]` | the default |
| `Kara persuasion [13/20]` | the default |
| `Kara rolls 13 (d20)` | `(\d+)\s*\(\s*d(\d+)\s*\)` |
| `Kara rolled a 13 on a d20` | `rolled a (\d+) on a d(\d+)` |
| `❰ Kara ❱ 13 ⁄ 20` | `(\d+)\s*[/⁄]\s*(\d+)` |
| `Kara: 13 (max 20)` | `(\d+)\s*\(max\s*(\d+)\)` |

Five things worth knowing before you write your own:

- **The pattern is searched for, not matched against the whole line.** It only has to turn up somewhere in it.
- **Start it at the number, not at the start of the line.** Everything in front of the match is taken as the name and what the roll was for, and that is what ends up above the die.
- **Both numbers have to be in the line.** The size is how the mod knows the roll is answering *your* command rather than somebody else's a second earlier, so a server that prints only the result cannot be followed.
- **It is already case insensitive**, `из`, `ИЗ` and `Из` alike. No need for `(?i)`.
- **Typed in the settings screen, backslashes go in once**: `\[\s*(\d+)`. Editing `config/roleplayers_dice.json` by hand, JSON wants them doubled: `"\\[\\s*(\\d+)"`. A pattern that does not compile is quietly ignored in favour of the default, so a typo cannot take the chat down with it.

Then roll once. If the die appears, the pattern found the line; if the roll goes straight into the chat as it always did, it did not.

## Source and licence

[Codeberg](https://codeberg.org/Glam_Ardor/roleplayers-dice) – LGPL 3.0 or later.
