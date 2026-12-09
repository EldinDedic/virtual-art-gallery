import {CartLine, OrderType} from './order.model';
import {galleryImageSource, type GalleryImageItem} from '../gallery/gallery-image-source';
import {rentalDays} from './rental-dates';

export const CART_LIMIT = 20;
export const GUEST_SELECTION_KEY = 'vag-guest-cart';

export type CartSelection = Pick<CartLine, 'artworkId' | 'type'>;
export type CartItem = CartLine & {unitCents: number; imageSrc: string};

export interface ArtworkOffer extends GalleryImageItem {
  artworkId: number;
  title: string;
  price: number;
  rentPrice: number;
  availabilityStatus: string;
}

export interface CartRentalPeriod {
  artworkId: number;
  from: string;
  through: string;
  maxDays: number;
}

export function readGuestSelection(): CartSelection[] {
  try {
    const stored: unknown = JSON.parse(localStorage.getItem(GUEST_SELECTION_KEY) ?? '[]');
    if (!Array.isArray(stored)) return [];

    const selection = new Map<number, CartSelection>();
    for (const item of stored.slice(0, CART_LIMIT)) {
      if (Number.isSafeInteger(item?.artworkId) && item.artworkId > 0 &&
          (item.type === 'BUYING' || item.type === 'RENTING')) {
        selection.set(item.artworkId, {artworkId: item.artworkId, type: item.type});
      }
    }
    return [...selection.values()];
  } catch {
    return [];
  }
}

export function saveGuestSelection(selection: CartSelection[]): void {
  if (selection.length) localStorage.setItem(GUEST_SELECTION_KEY, JSON.stringify(selection));
  else localStorage.removeItem(GUEST_SELECTION_KEY);
}

export function createCartItem(artwork: ArtworkOffer, type: OrderType): CartItem {
  const buying = type === 'BUYING';
  const price = buying ? artwork.price : artwork.rentPrice;
  const unitCents = Math.round((price + Number.EPSILON) * 100);
  return {
    artworkId: artwork.artworkId, title: artwork.title, type, unitCents,
    imageSrc: galleryImageSource(artwork, true),
    rentFrom: null, rentThrough: null, amount: buying ? unitCents / 100 : 0
  };
}

export function withRentalPeriod(line: CartItem, from: string, through: string, today: string,
                                 maxDays: number): CartItem | null {
  const days = rentalDays(from, through);
  if (from < today || days === null || days > maxDays) return null;
  return {...line, rentFrom: from, rentThrough: through, amount: line.unitCents * days / 100};
}
