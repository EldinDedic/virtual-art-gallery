// Coordinates in the original 784 × 557 photograph. The sofa spans x = 89 to 689.
const sofaPixels = 600;
const sofaCentimetres = 240;
const pixelsPerCentimetre = sofaPixels / sofaCentimetres;
const wallWidth = 530;
const wallHeight = 320;

export const roomPhoto = '/assets/vag/artwork-room.jpg';
export const originalRoomEtag = '"artwork_33e42608-9f5f-4078-877e-d0c0e9b7abf9.image"';

export function roomPlacement(size: string | null | undefined) {
  const dimensions = size?.trim().match(
    /^(\d+(?:[.,]\d+)?)\s*(mm|cm|m)?\s*[x×]\s*(\d+(?:[.,]\d+)?)\s*(mm|cm|m)?$/i
  );
  const unit = dimensions?.[4] ?? dimensions?.[2] ?? 'cm';
  const centimetres = (value: string, suffix: string) => {
    const factor = {mm: .1, cm: 1, m: 100}[suffix.toLowerCase() as 'mm' | 'cm' | 'm'];
    return Number(value.replace(',', '.')) * factor;
  };
  // The catalogue stores height first, then width.
  const height = dimensions ? centimetres(dimensions[1], dimensions[2] ?? unit) : 0;
  const width = dimensions ? centimetres(dimensions[3], dimensions[4] ?? unit) : 0;
  if (!Number.isFinite(width) || !Number.isFinite(height) || width <= 0 || height <= 0) {
    return {width: 32, height: 40, note: 'Vorschau ohne Maßstab'};
  }
  const scale = Math.min(pixelsPerCentimetre, wallWidth / width, wallHeight / height);
  return {
    width: width * scale / 784 * 100,
    height: height * scale / 557 * 100,
    note: scale < pixelsPerCentimetre ? 'Verkleinerte Vorschau' : ''
  };
}
