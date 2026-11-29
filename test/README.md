# Checking the style

## Visual check in JOSM

1. Add the local `MTB-Trailmap-JOSM-map-style.mapcss` in Map Paint Styles and place it above the base style in rendering order.
2. Open `test/sample_trails.osm` with **File → Open** and zoom to the data.
3. Zoom to levels 18–20, inspect each group and select a way to read its `ref` and tags.
4. Enable the optional width, visibility and smoothness text labels together. Enable the separate surface line to check its width as well. Keep the visibility and smoothness **line colours** off while checking MTB colours, since these settings intentionally replace the main casing colour.
5. Try with JOSM Standard and Potlatch 2 separately, then toggle the uphill line and text independently.
6. Enable **Mapping hints (QA) → Missing trail tags and way fixmes**. Check columns 7–9 below with each base style, then turn QA off: all purple/orange QA lines and missing-tag/fixme labels should disappear.

The geometry is artificial and arranged in nine columns near 0° latitude/longitude. The file contains 68 ways and 145 nodes and disables upload and download in JOSM. Do not copy its objects into a real mapping layer.

| Column / refs, top to bottom | What to check |
| --- | --- |
| `S01`–`S08`: `0-`, `0`, `1`, `2`, `3`, `4`, `5`, `6` | Existing colours remain unchanged; `0-` is turquoise. |
| `S09`–`S13`: `0+`, `1-`, `1+`, `2-`, `2+` | Each qualifier keeps its full text and uses its base class colour. |
| `S14`–`S15`: `10`, `2foo` | Unknown white colouring; never interpreted as S1 or S2. These tags are intentionally invalid. |
| `W01`–`W12`: missing, `0.59`, `0.6`, `0.89`, `0.9`, `1.79`, `1.8`, `1.81`, `1.8 m`, `1,8`, `1.8 ft`, `.5` | `1.8`, `1.81` and `1.8 m` use the wide category on every line. Metre suffix appears once. Unknown units and invalid values retain their original text and fallback widths. |
| `U01`–`U06`: uphill `0`–`5` without `mtb:scale` | Uphill text and line both appear; either can be switched off independently. |
| `A01`: `access=no` | Red restricted-access dashes. |
| `A02`–`A03`: general restriction with `bicycle=yes` / `designated` | No red generic access indicator. |
| `A04`: `access=no`, `bicycle=permissive` | Sparse permissive dashes (`2, 15`). |
| `A05`: `access=permissive`, `bicycle=yes` | No generic permissive indicator. |
| `A06`–`A07`: explicit `bicycle=no` / `private` | Restricted dashes (`4, 4`), including when general access is permissive. |
| `O01`–`O02`: restriction plus mud / vegetation | Red access line and separate blue / green obstacle line both remain. |
| `L01`–`L02`: all label tags on a path / track | Six labels occupy separate bands on the same way at zoom 18–20. Dense neighbouring ways can still overlap. |
| `N01`–`N09`: barrier / obstacle / no-exit / fixme nodes below column 6 | Existing icons and captions remain visible. |
| `Q01`–`Q08`: path tag-presence combinations | In order: all three tags missing; surface + visibility missing; scale + visibility missing; visibility missing; scale + surface missing; surface missing; scale missing; complete. The corresponding `MTB?`, `Surf?` and `Vis?` hints identify the absent attributes. `Q08` has no hint. |
| `Q09`–`Q16`: the same combinations on tracks | Same results as the path column. `Q16` has no hint. |
| `Q17`–`Q19`: complete trails with `fixme`, `fixme:surface` and uppercase `FIXME` | Orange FIXME marker only. Select the way to read the note. |
| `Q20`: missing visibility + fixme + access restriction + mud | A `Vis?` hint, purple underlay, orange fixme hint, red access and blue mud indicators coexist. Enable all attribute labels to check spacing. |
| `Q21`: residential way with `fixme:width` | Orange fixme hint without a missing-trail-tags hint. |
| `Q22`–`Q24`: footway, existing unknown values, unrelated `fixmefoo` key | No QA hint. The missing-tag check applies only to paths/tracks and checks presence rather than validity; `fixmefoo` is not a fixme key. |

The line hints start at zoom 15 and their labels at zoom 18. Missing optional information is a survey suggestion, not invalid OSM data. Compact missing-tag labels occupy their normal attribute positions. Very short ways and nearby ways can still cause placement problems.

## Dense curved-trail example

Open `test/dense_trails.osm` separately and enable QA with JOSM Standard or Potlatch 2. It contains 24 short, curved paths with shared junctions and a grass background (25 ways, 92 nodes total). Both upload and download are blocked.

Inspect the result around zoom 18–20. `Vis?` identifies missing visibility; `Surf?` identifies a missing surface; `MTB?` identifies missing difficulty. Each label sits in that attribute's usual band, close to the way. Check the complete paths, combined missing attributes and the access/mud example too.

The regression runner uses JOSM's actual text-placement strategy and font metrics to check that each compact hint fits as a whole label at zoom 19 on these curves, avoiding the glyph-by-glyph fallback that scatters a long offset label around bends.

## Automated regression check

Use a JDK 17 or newer and a compatible [JOSM jar](https://josm.openstreetmap.de/wiki/Download). Run from the repository root:

```sh
java -Djava.awt.headless=true -cp /path/to/josm-tested.jar test/StyleTest.java
```

For the installed macOS JOSM application, the jar is usually `/Applications/JOSM.app/Contents/app/josm-custom.jar`.

The test loads the actual MapCSS with JOSM's parser and evaluates style properties for scale qualifiers, invalid scales, width boundaries and units, bicycle/access combinations, independent obstacle layers, standalone uphill labels, label spacing at zoom 18–21, and default/toggled settings. It also loads the sample using JOSM's OSM reader. It runs offline and does not read or save your JOSM preferences.

QA checks cover all eight presence combinations on paths and tracks, complete and non-trail ways, ordinary/prefixed/uppercase fixmes, lookalike keys, zoom thresholds, independent layers, label spacing and the default-off setting.

To repeat the property checks with a base style, supply the MTB style followed by a local base-style MapCSS file:

```sh
java -Djava.awt.headless=true -cp /path/to/josm-tested.jar test/StyleTest.java MTB-Trailmap-JOSM-map-style.mapcss /path/to/base-style.mapcss
```

The runner applies the base style first. Base styles can contribute their own general-access indicators; bicycle-specific overrides in this style leave those inherited indicators unchanged.

These checks verify parsing and evaluated style properties. Use the visual check above to assess text placement on curved lines and interaction with other active styles.
