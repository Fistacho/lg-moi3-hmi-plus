"""Rebuild the listed dial-face textures for the HMI's interpolated renderer.

Run with Pillow on a workstation. Original supplied pixels remain in
assets/dial-faces/source/original; the production build packages only the
prepared top-level PNGs. RGBa is premultiplied RGBA, which prevents dark or
light fringes when the antialiased alpha edge is resampled.
"""
from pathlib import Path
import numpy as np
from PIL import Image
from scipy.ndimage import gaussian_filter1d, map_coordinates

HERE = Path(__file__).resolve().parent / 'assets/dial-faces'
SOURCE = HERE / 'source/original'
FACES = (
    'audi-inset', 'audi-4', 'cupra', 'dark-glossy', 'mib2p', 'minimal',
    'minimal-inset', 'seat', 'skoda', 'skoda-without-gloss', 'vw',
    'vw-inset', 'vw-2',
)
SIZE = (918, 918)


def prepare(name: str) -> None:
    source = SOURCE / (name + '.png')
    target = HERE / (name + '.png')
    if not source.is_file():
        raise FileNotFoundError(source)
    original = Image.open(source).convert('RGBA')
    if original.width != original.height:
        raise ValueError(f'{source} must be square')
    # PIL's premultiplied mode keeps transparent-edge colours from bleeding
    # into the visible ring. Bicubic avoids the bright/dark overshoot that
    # Lanczos introduced around some of the supplied chrome edges.
    base = np.asarray(original.convert('RGBa').resize(SIZE, Image.Resampling.BICUBIC), dtype=np.float32) / 255.0
    source_pixels = np.asarray(original, dtype=np.float32) / 255.0
    source_pixels[:, :, :3] *= source_pixels[:, :, 3:4]
    n = original.width
    angles = 4096
    radial_steps = int(n * 0.54 * 4) + 1
    theta = 2 * np.pi * np.arange(angles, dtype=np.float32) / angles
    radii = np.arange(radial_steps, dtype=np.float32) / 4
    sx = (n - 1) / 2 + radii[:, None] * np.cos(theta)[None, :]
    sy = (n - 1) / 2 + radii[:, None] * np.sin(theta)[None, :]
    source_coordinates = (sy, sx)

    scale = n / SIZE[0]
    output_y, output_x = np.indices(SIZE, dtype=np.float32)
    dx = (output_x - (SIZE[0] - 1) / 2) * scale
    dy = (output_y - (SIZE[1] - 1) / 2) * scale
    radius = np.hypot(dx, dy)
    angle = np.mod(np.arctan2(dy, dx), 2 * np.pi)
    output_coordinates = (radius * 4, angle * angles / (2 * np.pi))
    # Smooth each circular stroke along its circumference by about one source
    # pixel. This removes the staircase already baked into small source PNGs
    # while preserving radial stroke widths and broad lighting changes.
    angular_sigma = angles / (2 * np.pi * n * 0.4)
    polar = np.empty_like(base)
    for channel in range(4):
        unwrapped = map_coordinates(source_pixels[:, :, channel], source_coordinates,
                                    order=1, mode='constant', cval=0)
        unwrapped = gaussian_filter1d(unwrapped, angular_sigma, axis=1, mode='wrap')
        polar[:, :, channel] = map_coordinates(unwrapped, output_coordinates,
                                               order=1, mode='nearest')

    def smoothstep(low: float, high: float, value: np.ndarray) -> np.ndarray:
        t = np.clip((value - low) / (high - low), 0, 1)
        return t * t * (3 - 2 * t)

    weight = smoothstep(n * 0.20, n * 0.25, radius) * (1 - smoothstep(n * 0.49, n * 0.53, radius))
    premultiplied = np.clip(base * (1 - weight[:, :, None]) + polar * weight[:, :, None], 0, 1)
    alpha = premultiplied[:, :, 3]
    rgb = np.divide(premultiplied[:, :, :3], alpha[:, :, None],
                    out=np.zeros_like(premultiplied[:, :, :3]), where=alpha[:, :, None] > 0.001)
    result = np.concatenate((np.clip(rgb, 0, 1), alpha[:, :, None]), axis=2)
    prepared = Image.fromarray(np.rint(result * 255).astype(np.uint8), 'RGBA')
    prepared.save(target, format='PNG', optimize=True)
    print(f'{name}: {original.size} -> {prepared.size}')


if __name__ == '__main__':
    for face in FACES:
        prepare(face)
