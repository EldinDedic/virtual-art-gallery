import {inject, Injectable, signal, WritableSignal} from '@angular/core';
import {DOCUMENT} from '@angular/common';
import {takeUntilDestroyed} from '@angular/core/rxjs-interop';
import {fromEvent} from 'rxjs';

@Injectable({providedIn: 'root'})
export class ArtworkFavoritesService {
  private readonly browser = inject(DOCUMENT).defaultView;
  private readonly favorites = new Map<number, WritableSignal<boolean>>();

  constructor() {
    if (this.browser) {
      fromEvent<StorageEvent>(this.browser, 'storage').pipe(takeUntilDestroyed()).subscribe(event => {
        for (const [artworkId, state] of this.favorites) {
          if (event.key === null || event.key === this.storageKey(artworkId)) {
            state.set(this.read(artworkId));
          }
        }
      });
    }
  }

  isFavorite(artworkId: number): boolean {
    let state = this.favorites.get(artworkId);
    if (!state) {
      state = signal(this.read(artworkId));
      this.favorites.set(artworkId, state);
    }
    return state();
  }

  toggle(artworkId: number): boolean {
    try {
      const storage = this.browser?.localStorage;
      if (!storage) return false;
      const key = this.storageKey(artworkId);
      const next = storage.getItem(key) !== '1';
      if (next) storage.setItem(key, '1');
      else storage.removeItem(key);
      this.favorites.get(artworkId)?.set(next);
      return true;
    } catch {
      return false;
    }
  }

  private read(artworkId: number): boolean {
    try {
      return this.browser?.localStorage.getItem(this.storageKey(artworkId)) === '1';
    } catch {
      return false;
    }
  }

  private storageKey(artworkId: number): string {
    return `vag-artwork-favorite-${artworkId}`;
  }
}
