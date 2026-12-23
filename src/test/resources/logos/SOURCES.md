# Logo files

Pictures for the tests of the logo of a company. All are made up, not taken from a site (drawn by a small Java
program, the WebP converted from the PNG with `cwebp -lossless`):

| File | What it stands for |
|---|---|
| `square-200.jpg` | a square logo as a progressive JPEG of 200 by 200 pixels: a green tile with a white circle |
| `square-256.png` | a square logo: a violet tile with a white bar |
| `square-256.webp` | the same as WebP |
| `wide-400x100.png` | a wide logo of 400 by 100 pixels: a dark bar from an eighth to seven eighths of the width on a transparent ground |
| `tiny-16.png` | a favicon of 16 pixels, too small |
| `favicon-16-48.ico` | an icon file with a 16 and a 48 pixel picture, 32-bit BMP entries, as browsers and Windows write `favicon.ico` |
| `favicon-16-32.ico` | an icon file with a 16 and a 32 pixel picture, 32-bit BMP entries: the `favicon.ico` at the root of a site whose largest picture is just large enough (written by a small Python program) |
| `not-an-image.html` | a page a server sends instead of a picture |
| `logo.svg` | a vector logo |
| `e2e-square-128.png`, `e2e-wide-128.png` | `square-256.png` and `wide-400x100.png` as the server stores them (PNG of 128 by 128): the logos of Helvetic Payments AG and Lakeside Consulting GmbH in the e2e data |
| `readme-payments-128.png`, `readme-mobility-128.png`, `readme-data-128.png`, `readme-rail-128.png` | the logos of four made-up companies in the pictures of the README (`ReadmeData`): a white sign on a coloured tile, drawn as SVG and rendered with `rsvg-convert` |
