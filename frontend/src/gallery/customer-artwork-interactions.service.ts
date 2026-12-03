import {HttpClient} from '@angular/common/http';
import {inject, Injectable, signal} from '@angular/core';

interface CustomerArtworkState {
  artworkId: number;
  stars: number | null;
  favorite: boolean;
}

interface InteractionState {
  stars: number | null;
  favorite: boolean;
  ratingSaving: boolean;
  ratingSaved: boolean;
  ratingError: string;
  favoriteSaving: boolean;
  favoriteError: string;
}

const emptyState: InteractionState = {
  stars: null, favorite: false, ratingSaving: false, ratingSaved: false, ratingError: '',
  favoriteSaving: false, favoriteError: ''
};

const endpoint = '/api/customer/artwork-interactions';

@Injectable({providedIn: 'root'})
export class CustomerArtworkInteractions {
  private readonly http = inject(HttpClient);
  private readonly entries = signal(new Map<number, InteractionState>());
  private readonly knownViews = new Set<number>();
  private readonly pendingViews = new Set<number>();
  private session: object | null = null;
  readonly loadState = signal<'idle' | 'loading' | 'ready' | 'error'>('idle');

  start(): void {
    this.clear();
    this.session = {};
    this.load();
  }

  clear(): void {
    this.session = null;
    this.entries.set(new Map());
    this.knownViews.clear();
    this.pendingViews.clear();
    this.loadState.set('idle');
  }

  load(): void {
    const session = this.session;
    if (!session || this.loadState() === 'loading' || this.loadState() === 'ready') return;

    this.loadState.set('loading');
    this.http.get<CustomerArtworkState[]>(endpoint).subscribe({
      next: states => {
        if (session !== this.session) return;
        const entries = new Map<number, InteractionState>();
        for (const {artworkId, stars, favorite} of states) {
          entries.set(artworkId, {...emptyState, stars, favorite});
          this.knownViews.add(artworkId);
        }
        this.entries.set(entries);
        this.loadState.set('ready');
      },
      error: () => {
        if (session === this.session) this.loadState.set('error');
      }
    });
  }

  stateFor(artworkId: number): InteractionState {
    return this.entries().get(artworkId) ?? emptyState;
  }

  view(artworkId: number): void {
    const session = this.session;
    if (!session || this.knownViews.has(artworkId) || this.pendingViews.has(artworkId)) return;

    this.pendingViews.add(artworkId);
    this.http.put<void>(`${endpoint}/${artworkId}/view`, null).subscribe({
      next: () => {
        if (session !== this.session) return;
        this.pendingViews.delete(artworkId);
        this.knownViews.add(artworkId);
      },
      error: () => {
        if (session === this.session) this.pendingViews.delete(artworkId);
      }
    });
  }

  rate(artworkId: number, stars: number): void {
    const session = this.session;
    if (!session || this.loadState() !== 'ready' || this.stateFor(artworkId).ratingSaving) return;

    this.update(artworkId, {ratingSaving: true, ratingSaved: false, ratingError: ''});
    this.http.put<void>(`${endpoint}/${artworkId}/rating`, {stars}).subscribe({
      next: () => {
        if (session !== this.session) return;
        this.knownViews.add(artworkId);
        this.update(artworkId, {stars, ratingSaving: false, ratingSaved: true});
      },
      error: () => {
        if (session === this.session) {
          this.update(artworkId, {ratingSaving: false, ratingError: 'Die Bewertung konnte nicht gespeichert werden.'});
        }
      }
    });
  }

  toggleFavorite(artworkId: number): void {
    const session = this.session;
    const current = this.stateFor(artworkId);
    if (!session || this.loadState() !== 'ready' || current.favoriteSaving) return;

    const favorite = !current.favorite;
    this.update(artworkId, {favoriteSaving: true, favoriteError: ''});
    this.http.put<void>(`${endpoint}/${artworkId}/favorite`, {favorite}).subscribe({
      next: () => {
        if (session !== this.session) return;
        this.knownViews.add(artworkId);
        this.update(artworkId, {favorite, favoriteSaving: false});
      },
      error: () => {
        if (session === this.session) {
          this.update(artworkId, {favoriteSaving: false, favoriteError: 'Der Favorit konnte nicht gespeichert werden.'});
        }
      }
    });
  }

  private update(artworkId: number, changes: Partial<InteractionState>): void {
    this.entries.update(entries => new Map(entries).set(artworkId, {...this.stateFor(artworkId), ...changes}));
  }
}
