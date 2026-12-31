export interface ArtworkSize {
  height: string;
  width: string;
}

// Keep decimal digits intact when converting older measurements to centimetres.
function centimetres(value: string, unit: string): string {
  const [whole, fraction = ''] = value.split(/[.,]/);
  const shift = unit.toLowerCase() === 'm' ? 2 : unit.toLowerCase() === 'mm' ? -1 : 0;
  const digits = '0' + whole + fraction + '00';
  const point = 1 + whole.length + shift;
  const integer = digits.slice(0, point).replace(/^0+(?=\d)/, '');
  const decimals = digits.slice(point).replace(/0+$/, '');
  return decimals ? integer + ',' + decimals : integer;
}

export function parseArtworkSize(value: string | null | undefined): ArtworkSize | null {
  const match = value?.trim().match(
    /^(\d+(?:[.,]\d+)?)\s*(mm|cm|m)?\s*[x×]\s*(\d+(?:[.,]\d+)?)\s*(mm|cm|m)?$/i
  );
  if (!match) return null;
  const unit = match[4] ?? match[2] ?? 'cm';
  const height = centimetres(match[1], match[2] ?? unit);
  const width = centimetres(match[3], match[4] ?? unit);
  return height === '0' || width === '0' ? null : {height, width};
}

export function formatArtworkSize({height, width}: ArtworkSize): string | null {
  const dimensions = parseArtworkSize(`${height} × ${width} cm`);
  if (!dimensions) return null;
  const size = `${dimensions.height} × ${dimensions.width} cm`;
  return size.length <= 255 ? size : null;
}
