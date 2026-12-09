export interface GalleryImage {
  image?: string;
  imageUrl?: string;
  thumbnailUrl?: string;
}

export interface GalleryImageItem {
  artworkId?: number;
  galleryThumbnailUrl?: string | null;
  imageDtoList?: GalleryImage | null;
  imageEntity?: GalleryImage | null;
}

export function galleryImageSource(item: GalleryImageItem, preview = false): string {
  const image = item.imageDtoList ?? item.imageEntity;
  if (preview && item.galleryThumbnailUrl) return item.galleryThumbnailUrl;
  if (preview && image?.thumbnailUrl) return image.thumbnailUrl;
  if (image?.imageUrl) return image.imageUrl;
  return image?.image ? 'data:image/jpeg;base64,' + image.image : placeholder(item);
}

export function useGalleryImageFallback(event: Event, item: GalleryImageItem): void {
  const image = event.target as HTMLImageElement;
  const localPlaceholder = placeholder(item);
  const fallback = '/vag-assets/artwork-placeholder.png';
  const source = image.getAttribute('src');
  if (source !== fallback) image.src = source === localPlaceholder ? fallback : localPlaceholder;
}

function placeholder(item: GalleryImageItem): string {
  return item.artworkId ? '/assets/vag/default_artwork.png' : '/assets/vag/artist_default.png';
}
