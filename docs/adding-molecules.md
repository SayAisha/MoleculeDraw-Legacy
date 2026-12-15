# Adding or fixing a drawing

One JSON file per material, at `assets/<namespace>/molecules/<material>.json`. The namespace and name come from the GregTech material id, so `gregtech:acetic_acid` is `assets/gregtech/molecules/acetic_acid.json`.

You can put the file in a resource pack with that folder layout. It overrides the one in the jar, so you can fix a drawing without building the mod. Reload resources with F3+T to see it.

The format is the one from the [original mod](https://github.com/RubenVerg/gregtech-molecule-drawings). Files from there load here unchanged.

## Layout

```json
{
  "contents": [
    { "type": "atom", "index": 0, "x": 0.0, "y": 0.0, "element": "" },
    { "type": "atom", "index": 1, "x": 0.866, "y": 0.5, "element": "" },
    { "type": "atom", "index": 2, "x": 1.732, "y": 0.0, "element": "O", "right": "H" },
    { "type": "bond", "a": 0, "b": 1, "lines": ["solid"] },
    { "type": "bond", "a": 1, "b": 2, "lines": ["solid"] }
  ]
}
```

That's ethanol. Coordinates are in bond lengths, so a normal bond is about 1.0 long. `y` points up. `u` and `v` work in place of `x` and `y`. They are a skewed grid with 60 degrees between the axes (x is (u + v) times cos 30 and y is (u - v) over 2), which makes hexagons easy to lay out.

## Atoms

- `index` is how bonds refer to it. Indexes don't need to be in order but they have to be unique.
- `element` is the main label. An empty string is an invisible carbon, which is how skeletal formulas work.
- `above`, `below`, `left` and `right` add labels next to the main one, like `H` on an oxygen.
- A label can be a symbol like `"H"`, a pair like `["H", 3]` for H₃, or an object like `{ "symbol": "O⁻" }`.
- The object form takes `invisible` and `color`. A color is a number, a `#rrggbb` string or an object with `color` and `optional`. Optional colours turn off with `color.colors`.

## Bonds

- `a` and `b` are atom indexes.
- `lines` has one entry per line: `solid`, `dotted`, `thick`, `inward` or `outward`. Two `solid` entries make a double bond.
- `centered: true` puts a double or triple bond on the axis instead of to one side.
- The original's older `bond_type` field (`single`, `double`, `triple` and so on) still loads.

## Other pieces

- `parens` draws brackets around a set of atoms. It takes `atoms` (indexes), and optional `sub` and `sup` text. Polymers use `"sub": "n"`.
- `benzene` draws a six-ring from six atom indexes, or `start_index` and `count`. It takes the position of the first two atoms as `x0`, `y0`, `x1`, `y1` and an `angle`. It follows the `benzeneCircle` config.
- `circle` draws an ellipse around the middle of the listed `atoms`. Give it `x` and `y` for the two radii, or a 2 by 2 matrix as `a00`, `a01`, `a10`, `a11`.

## Checking it

Turn on `debug.debugMode` in the config to draw the index next to every atom. That helps a lot when you're matching bonds to atoms.

To render a folder of files to PNG in the dev client, use the self-test:

```
JAVA_TOOL_OPTIONS="-Dmoldraw.selftest=/tmp/out -Dmoldraw.extra=/path/to/jsons" ./gradlew -PwithSelfTest runClient
```

Bad files don't crash anything. The mod logs the file name and skips it.

## Alloys

Alloys don't need a file. Add the material id to `assets/moldraw/alloys.json`. The slices come from the material's components in GregTech. With `alloy.recursive` on, compounds inside the alloy are broken down to elements.
