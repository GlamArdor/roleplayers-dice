# Roleplayer's Dice

[![Support me on Boosty](https://img.shields.io/badge/Support_me-Boosty-F15F2C?logo=boosty&logoColor=white)](https://boosty.to/glam_ardor?utm_source=git&utm_medium=readme&utm_campaign=roleplayers-dice)

A client side Fabric mod that turns a roll on a roleplay server into a scene out of Baldur's Gate 3. The server prints the result the instant it is asked for; the mod holds that line back, shows a die, waits for the click, spins it, stops it on the number that actually came up, spells out the verdict, and only then lets the line into the chat.

One jar for **1.20.5 – 1.21.11**, fourteen versions of the game.

![a twenty sided die glowing gold on a critical success, the verdict written under it](gallery/2-critical-success.png)

## How it works

A player types `/dice 20 strength of the blow`. The command goes to the server exactly as typed – the mod does not intercept it or rewrite it, it only notes that it went and out of what. The server answers with a line like

```
Eliandrelle von Silverheim strength of the blow [13 out of 20]
```

The mod recognises it by a pattern, takes it out of the chat, queues it and shows a die. Then:

1. The die appears in the middle of the screen, "Name: what the roll is for" above it and the hint "left click to throw" below. While nobody has thrown it, it does not hang there motionless: it turns slowly, shivers, and every couple of seconds it hops and comes down with a short rattle – and the longer it is ignored, the more impatient it gets. The words stay where they are: the die hops, not the heading. A long line wraps rather than running off the screen, and how wide it gets and how many rows it may take are both settings. Switched off by the "die fidgets while it waits" setting. There is an automatic throw as well, also in the settings.
2. A click throws it. **Holding** the button instead puts the die in your hand: the camera freezes, a pointer appears, and the die follows it a moment late – that gap is the weight of the thing. The same gap tips it over: as it is hauled about the die leans into the direction it is going, the leading face turning away from the camera and the trailing one coming into view, and a sideways jerk banks it over like a tower as well. The lean hangs on a spring, so a hand that stops dead leaves the die rocking rather than snapping upright. Let go and it flies where the hand was going, and the harder it was going the further it goes: the direction picks the axis it turns about, the speed picks how many times it goes over, and the die carries on that way for a moment before coming back to the middle. The camera does not move at all, so from the outside a player throwing a die stands still instead of jerking their head at nothing. It tumbles about a random axis, slows, and over the last third of the throw is guided onto the face it has to land on – so what comes up is precisely the number the server sent, standing upright rather than at some random angle. While it is in the air you can hear it roll: not a drone but a run of knocks, thinning out as it slows, because that is what a rolling die sounds like.
3. It lands where it was thrown: a knock, and the number large on the face – but only the number so far. The colour of the result, the glow, the flash and the sound of the outcome are one event with the words, and that event waits until the die has come to rest. The die holds still long enough for the number to be read, walks back to the middle unhurried, and only once it has properly stopped does the verdict arrive – **critical failure / failure / success / critical success** – and the line "13 out of 20" with it. That order matters: words that appear and then travel across the screen after the die read as a mistake. You can throw it anywhere: the pointer goes over the whole screen, and the die is allowed everything except hanging off the edge. The name and what the roll is for never move.
4. The die fades, and the line it was standing in for goes back into the chat in its original form, with every colour, hover and clickable piece intact.

![a die waiting to be thrown over a roleplay conversation in the chat](gallery/1-waiting.png)

Every player's die is their own colour, worked out from their UUID – exactly the colour the Voice Subtitles mod gives their speech. Whoever speaks in pale green throws pale green dice, and on a square where ten people are rolling that is clearer than any heading. When the server does not say whose roll it is, two colours are left: bone for your own and blue grey for everybody else's, both configurable.

Somebody else's roll is compact by default: a small die by the right edge, no dimming of the world and no waiting to be clicked, because it is not yours to throw. Turn it off and other people's rolls play out full size like your own.

There is always a way out of a throw. **Escape** puts the die away and prints the result at once – the game menu does not open on that press, and the next one opens it as usual. **Taking damage** removes the die instantly: a die in the middle of the screen with the world dimmed behind it is far too good a cover for somebody who has just walked up behind you. Both can be switched off.

Other people's rolls are left alone by default, but can be turned on. Several rolls at once play one after another; anything over the queue limit goes straight to the chat.

Nothing is ever lost: a die nobody clicks throws itself on a timeout; if there is nothing to draw the animation on (no world, or the HUD hook did not apply) the line is released immediately; and everything still held is printed when you leave the server.

## How a line is recognised as yours

By two things at once: the command went out no more than a few seconds ago, and the size of the die in the answer matches the one that was asked for. On a busy square where three other people are rolling in the same second that is enough, because their numbers are different. The pattern and both thresholds are settings; out of the box it reads `[13 из 20]`, `[13 of 20]`, `[13 out of 20]` and `[13/20]`.

The command names are configurable too: `dice`, `roll`, `кубик` and `бросок` by default. The mod understands `/dice 20`, `/dice d20` and `/dice 2d6` alike.

### Teaching it your server's wording

Plugins word the result however they please, so the line the mod looks for is a setting: **Result pattern**, a regular expression with **two capture groups: the number that came up first, the size of the die second**. That is the whole contract. The default is

```
\[\s*(-?\d+)\s*(?:из|out\s+of|of|/)\s*(-?\d+)\s*]
```

and when the server does something else:

| The server prints | Pattern |
| --- | --- |
| `Kara persuasion [13 out of 20]` | the default |
| `Кара убеждение [13 из 20]` | the default |
| `Kara persuasion [13/20]` | the default |
| `Kara rolls 13 (d20)` | `(\d+)\s*\(\s*d(\d+)\s*\)` |
| `Kara rolled a 13 on a d20` | `rolled a (\d+) on a d(\d+)` |
| `❰ Kara ❱ 13 ⁄ 20` | `(\d+)\s*[/⁄]\s*(\d+)` |
| `Kara: 13 (max 20)` | `(\d+)\s*\(max\s*(\d+)\)` |

Five things worth knowing before writing your own:

- **The pattern is searched for, not matched against the whole line.** It only has to turn up somewhere in it.
- **Start it at the number, not at the start of the line.** Everything in front of the match is taken as the name and what the roll was for, and that is what ends up above the die.
- **Both numbers have to be in the line.** The size is how the mod knows the line is answering *your* command rather than somebody else's a second earlier, so a server that prints only the result cannot be followed.
- **It is already case insensitive.** `из`, `ИЗ` and `Из` all match; there is no need for `(?i)`.
- **Typed into the settings screen, backslashes go in once**: `\[\s*(\d+)`. Editing `config/roleplayers_dice.json` by hand, JSON wants them doubled: `"\\[\\s*(\\d+)"`. A pattern that does not compile is quietly replaced by the default, so a typo cannot take the chat down with it.

Then roll once. If the die appears, the pattern found the line; if the result goes into the chat as it always did, it did not.

![somebody else's roll, small and off to the side of the screen](gallery/5-someone-else.png)

## The name and what the roll is for

Above the die stands "Name: what they are rolling for". It is worked out of the server's own line in three ways, in descending order of how much each can be trusted:

1. Your own roll, where the command said what it was for. The line ends in exactly those words, so everything in front of them is the name, exactly as the server writes it.
2. Somebody else's roll on a server that tags names with a `show_entity` hover. The hover carries a uuid, so the name is read out of the player list and taken off the front of the line, leaving what the roll was for.
3. Neither. Then the whole prefix is treated as the name, because a name with the skill stuck to it still reads, and a skill printed as though it were somebody's name does not.

## The die

Five solids: d4, d6, d8, d12, d20. By default the shape is picked from the number in the command, and anything unusual (d100 and the like) is thrown on a twenty sided body.

The numbers on the faces are all different, as on a real die: they are drawn without repeats, and the number that came up is not written over the winning face but swapped onto it (otherwise the die lost one number and showed another twice). If the roll was out of more than the die has faces – d100 on a d20 – the faces get twenty different numbers out of the hundred. If out of fewer, repeats are unavoidable, and then the numbers are spread as evenly as the solid allows.

A six sided die carries pips rather than numerals by default, the way an ordinary die does; switchable. The numerals are one size across the whole die: the height is worked out once, from the widest number the die carries, so a two digit number is wider than a one digit number rather than shorter, and a 6 with its underline is no smaller than a 1.

The numerals are engraved in the plane of their own faces: each is drawn in the coordinate system of its face and tilts, squashes and disappears over the edge along with it. So a numeral cannot climb onto a neighbouring face any more than the face itself can, and its size is settled once, in model coordinates, against the largest circle that fits inside a face. Sixes and nines are underlined, as on real dice.

All of it is drawn by hand, in rectangles, through `DrawContext.fill`: a rasteriser of the mod's own with per scanline anti-aliasing (`render/Raster.java`), a stroke font of its own for the numerals (`render/Digits.java`), and geometry of its own that builds faces out of vertices rather than storing index lists (`render/Solid.java`). There is exactly one reason for that: everything else – textures, vertex buffers, render layers, matrices – was rewritten at least twice between 1.20.5 and 1.21.11, and `fill` was not. Hence one jar for the whole range.

## What a frame costs

A rectangle is expensive somewhere other than where you would think. Since 1.21.6 the game puts every rectangle handed to `fill` into a layer, and to work out which layer it compares that rectangle with all the ones already there until it finds one that intersects (`GuiRenderState.findAndGoToLayerIntersecting`). Rectangles tiling a picture never intersect, so each one walks past all of its predecessors and the cost of a frame grows as the square of their number. The first version handed the game 14,600 rectangles a frame: 107 million comparisons, and nine frames a second.

Three measures, all of them checkable with `tools/PerfCheck.java`, which counts both the rectangles and the comparisons against a model of the same algorithm:

1. **The picture first, the rectangles after.** Between `Raster.begin` and `Raster.flush` nothing reaches the game: the solids, the edges, the strokes of the numerals and the glow are composed into a buffer of the mod's own, and only the finished picture is cut into rectangles, merged along both axes. Pay for what is visible rather than for what it was assembled from: 14,600 to 4,600.
2. **The glow as a formula rather than a stack of discs.** Sixteen overlaid circles drew the middle sixteen times over; now it is one pass with a falloff cubic in distance, a ladder stepping by an eighth of the current alpha (fine steps where there is little colour, coarse ones where there is a lot, or the edge ends in a visible ring) and patches three pixels across, because there is nothing in a soft haze for anything to be sharp about. It came out smoother than before as well: 5,890 to 1,640.
3. **An anchor every four rows.** An empty rectangle the full width, which draws nothing but intersects every rectangle on its rows, so the search for a layer trips over it at once instead of walking the whole frame. No more often than that: each anchor starts a layer, and layers are walked too. 10.7 million comparisons to 540,000.

All told, a d20 in its heaviest pose: 4,100 rectangles and 472,000 comparisons instead of 14,600 and 107 million, which is two hundred times less work on the game's side, and the rasteriser itself got twice as cheap.

Past that is the floor: the rectangles that remain are not waste, they are anti-aliased edges. Every sloping edge costs a rectangle per row, and a die a hundred and twenty rows tall, with ten visible faces, their edges and their numerals, costs exactly that. Measured by trying it: dropping the anti-aliasing saves 4%, not drawing numerals on nearly edge-on faces 0.4%, thinner edges 3%. So anyone who really runs into this needs switches rather than percentages, and there are two: the **glow** is 23% of the rectangles (it is a smooth gradient, the worst thing there is to ask of rectangles), the **edges** another 20%. Together: 4,100 to 2,500.

What else was cut without touching the die itself: the glow uses patches twice as coarse on its outskirts as in the middle (the ladder steps there are a two hundred and fiftieth apiece, there is nothing to look at, and that is where most of the rings are), and text is outlined with four offsets instead of eight, because with a straight stroke font the four corner offsets land where the side ones have already been. Every outline is a whole line of text assembled again.

To measure it yourself:

```
javac -encoding UTF-8 -d build/tools-perf tools/stub/net/minecraft/client/gui/DrawContext.java \
      src/main/java/com/glamardor/roleplayersdice/render/*.java \
      src/main/java/com/glamardor/roleplayersdice/config/DiceShape.java tools/PerfCheck.java
java -cp build/tools-perf PerfCheck
java -Drpdice.glow=0 -Drpdice.edges=0 -cp build/tools-perf PerfCheck
```

## Settings

The die does not have to hang in the middle of the screen: the horizontal and vertical offsets move the whole scene anywhere, a corner included.

![the settings screen, transparent, with a die throwing itself behind it](gallery/6-settings.png)

`/roleplayersdice`, or Mod Menu. The screen is transparent, the die behind it throws itself while the settings are open, and it changes as the settings are edited. There is a Cloth Config version (one list, categories down the side, one search) and a built in one for when Cloth is not installed.

Commands:

```
/roleplayersdice              open the settings
/roleplayersdice demo         throw an example
/roleplayersdice on | off
```

## About the version range

The range was not decided by eye. `tools/CompatCheck.java` reads the built jar, pulls out every reference to Minecraft in it (after remapping they are intermediary names, and those are stable across versions by construction) and checks each one, with its exact signature, against the intermediary mappings of every version in the range:

```
javac -d build/tools-compat tools/CompatCheck.java
java -cp build/tools-compat CompatCheck build/libs/roleplayers-dice-<version>.jar build/mappings
```

What the check turned up, and what was done about it:

- `InGameHud.render` took a float before 1.20.5 and a tick counter after. Two hooks, each optional; the second names its target in intermediary and asks not to be remapped, because otherwise there is no reaching a signature the build's mappings do not have.
- `SoundManager.play` returns a handle from 1.21.6 and returned nothing before. Sound goes through `player.playSound`, whose signature never changed.
- `DrawContext.drawText` returned a width before 1.21.6 and nothing after. It is found by reflection on the argument types (`render/Labels.java`).
- `Mouse.onMouseButton` takes a button object instead of two ints from 1.21.9. The hook is optional; where it did not apply the press is caught through the attack key binding, so the die is still thrown by clicking, and the click merely reaches the world as well.
- `Screen.applyBlur` changed twice. The injection is optional: on versions where it did not apply, the settings keep the vanilla blur behind them.
- `HoverEvent.ShowEntity` was a different type before 1.21.5. The only place it is named is isolated in `roll/HoverNames.java`, where the first `NoClassDefFoundError` stops hovers being asked about for good, and the name is taken from the line itself.

None of those refusals can leave a line stuck in limbo: if the HUD hook did not apply, the mod knows, and holds no lines at all.

Built and run for real on 1.21.8. The geometry of the solids and the rasteriser are checked without the game: `tools/SolidCheck.java` and `tools/RasterPreview.java` draw dice into PNGs through the same code that draws them on screen.

## Building

```
./gradlew build
```

The jar comes out as `build/libs/roleplayers-dice-1.0.0+1.20.5-1.21.11.jar`. Fabric API is required; Cloth Config and Mod Menu are optional.

## Licence

LGPL 3.0 or later.

## Links

This mod is free. If you like it, [support me on Boosty](https://boosty.to/glam_ardor?utm_source=git&utm_medium=readme&utm_campaign=roleplayers-dice): it helps me keep making new ones. My Figura avatars live there too.

[Boosty](https://boosty.to/glam_ardor?utm_source=git&utm_medium=readme&utm_campaign=roleplayers-dice) · [Modrinth](https://modrinth.com/user/Glam_Ardor) · [GitHub](https://github.com/GlamArdor) · [Codeberg](https://codeberg.org/Glam_Ardor) · [Discord](https://discord.com/users/276416041188458499)
