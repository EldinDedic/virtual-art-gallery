import {CartLine, OrderType, RentalQuote} from './order.model';
import {galleryImageSource, type GalleryImageItem} from '../gallery/gallery-image-source';

export const CART_LIMIT = 20;
export const GUEST_SELECTION_KEY = 'vag-guest-cart';

export type CartSelection = Pick<CartLine, 'artworkId' | 'type'>;
export type CartItem = CartLine & {imageSrc: string; rentalQuote?: RentalQuote; continuationOnly?: boolean};
export type BookingStatus = 'AVAILABLE' | 'RENTED' | 'SOLD';
export type ArtworkBookings = Partial<Record<number, BookingStatus>>;

export interface ArtworkOffer extends GalleryImageItem {
  artworkId: number;
  title: string;
  price: number;
  rentPrice: number;
  availabilityStatus: string;
  bookingStatus?: BookingStatus;
}

export function artworkIsBookable(artwork: ArtworkOffer, type: string): boolean {
  return artwork.bookingStatus !== 'RENTED' && artwork.bookingStatus !== 'SOLD'
    && (artwork.availabilityStatus === type || artwork.availabilityStatus === 'BOTH');
}

export interface CartRentalPeriod {
  artworkId: number;
  from: string;
  through: string;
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
  const amount = type === 'BUYING' ? Math.round((artwork.price + Number.EPSILON) * 100) / 100 : 0;
  return {
    artworkId: artwork.artworkId, title: artwork.title, type,
    imageSrc: galleryImageSource(artwork, true),
    rentFrom: null, rentThrough: null, amount
  };
}
