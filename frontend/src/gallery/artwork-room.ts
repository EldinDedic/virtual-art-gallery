import {parseArtworkSize} from './artwork-size';

// Coordinates in the original 784 × 557 photograph. The sofa spans x = 89 to 689.
const sofaPixels = 600;
const sofaCentimetres = 240;
const pixelsPerCentimetre = sofaPixels / sofaCentimetres;
const wallWidth = 530;
const wallHeight = 320;

export const roomPhoto = '/assets/vag/artwork-room.jpg';
export const originalRoomEtag = '"artwork_33e42608-9f5f-4078-877e-d0c0e9b7abf9.image"';

export function roomPlacement(size: string | null | undefined) {
  const dimensions = parseArtworkSize(size);
  if (!dimensions) {
    return {width: 32, height: 40, note: 'Vorschau ohne Maßstab'};
  }
  const height = Number(dimensions.height.replace(',', '.'));
  const width = Number(dimensions.width.replace(',', '.'));
  const scale = Math.min(pixelsPerCentimetre, wallWidth / width, wallHeight / height);
  return {
    width: width * scale / 784 * 100,
    height: height * scale / 557 * 100,
    note: scale < pixelsPerCentimetre ? 'Verkleinerte Vorschau' : ''
  };
}
