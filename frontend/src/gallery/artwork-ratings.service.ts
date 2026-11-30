import {HttpClient, HttpErrorResponse} from '@angular/common/http';
import {inject, Injectable, Signal, signal, WritableSignal} from '@angular/core';

interface RatingSummary {
  average: number | null;
  count: number;
  ownStars: number | null;
}

interface CatalogRating {
  artworkId: number;
  ratingAverage?: number | null;
  ratingCount?: number;
  ownRatingStars?: number | null;
}

interface RatingState {
  summary: RatingSummary;
  saving: boolean;
  saved: boolean;
  error: string;
  revision: number;
}

@Injectable({providedIn: 'root'})
export class ArtworkRatingsService {
  private readonly http = inject(HttpClient);
  private readonly ratings = new Map<number, WritableSignal<RatingState>>();
  private lastSavedRevision = 0;

  get revision(): number {
    return this.lastSavedRevision;
  }

  stateFor(artworkId: number): Signal<RatingState> {
    return this.entry(artworkId);
  }

  loadCatalog(artworks: readonly CatalogRating[], requestedRevision: number): void {
    for (const artwork of artworks) {
      const entry = this.entry(artwork.artworkId);
      const current = entry();
      // Keep a vote that was saved after this catalog request started.
      if (current.saving || current.revision > requestedRevision) continue;
      entry.set({
        ...current,
        summary: {
          average: artwork.ratingAverage ?? null,
          count: artwork.ratingCount ?? 0,
          ownStars: artwork.ownRatingStars ?? null
        }
      });
    }
  }

  rate(artworkId: number, stars: number): void {
    const entry = this.entry(artworkId);
    if (entry().saving) return;
    entry.update(state => ({...state, saving: true, saved: false, error: ''}));
    this.http.put<RatingSummary>(`/api/public/artworks/${artworkId}/rating`, {stars}).subscribe({
      next: summary => entry.set({
        summary,
        saving: false,
        saved: true,
        error: '',
        revision: ++this.lastSavedRevision
      }),
      error: (response: HttpErrorResponse) => entry.update(state => ({
        ...state,
        saving: false,
        error: response.status === 400
          ? 'Erlaube Cookies und lade die Galerie neu, um zu bewerten.'
          : 'Die Bewertung konnte nicht gespeichert werden. Versuche es erneut.'
      }))
    });
  }

  private entry(artworkId: number): WritableSignal<RatingState> {
    let entry = this.ratings.get(artworkId);
    if (!entry) {
      entry = signal<RatingState>({
        summary: {average: null, count: 0, ownStars: null},
        saving: false,
        saved: false,
        error: '',
        revision: 0
      });
      this.ratings.set(artworkId, entry);
    }
    return entry;
  }
}
