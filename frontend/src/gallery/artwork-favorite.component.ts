import {Component, input, OnInit, signal} from '@angular/core';

@Component({
  selector: 'vag-artwork-favorite',
  host: {'(window:storage)': 'refreshFavorite($event)'},
  template: `
    <button type="button" aria-label="Favorit" title="Favorit merken oder entfernen"
            [attr.aria-pressed]="active()" (click)="toggleFavorite()">
      <img #icon src="/assets/vag/artwork-favorite-flame.png" alt="" (error)="icon.hidden = true">
      <span class="flame-fallback" aria-hidden="true">🔥</span>
    </button>
    @if (saveFailed()) {
      <span class="favorite-error" role="alert">Favorit konnte im Browser nicht gespeichert werden.</span>
    }
  `,
  styles: `
    :host { position: relative; display: block; }
    button {
      display: grid;
      place-items: center;
      inline-size: var(--artwork-action-size, 2.75rem);
      min-block-size: 2.75rem;
      padding: 0;
      border: 1px solid transparent;
      background: transparent;
      color: #702e39;
    }
    button:hover, button:focus-visible { background: #f3e8dc; }
    button[aria-pressed="true"] { background: #f0d9cf; border-color: #a47162; }
    img { inline-size: 1.1rem; block-size: 1.3rem; margin: 0; object-fit: contain; }
    .flame-fallback { display: none; }
    img[hidden] + .flame-fallback { display: block; }
    .favorite-error {
      position: absolute;
      z-index: 1;
      inset-inline-end: 0;
      inline-size: 13rem;
      padding: .5rem;
      background: #faf1e3;
      border: 1px solid #946b5f;
    }
  `
})
export class ArtworkFavoriteComponent implements OnInit {
  readonly artworkId = input.required<number>();
  readonly active = signal(false);
  readonly saveFailed = signal(false);

  private get storageKey(): string {
    return `vag-artwork-favorite-${this.artworkId()}`;
  }

  ngOnInit(): void {
    this.loadFavorite();
  }

  refreshFavorite(event: StorageEvent): void {
    if (event.key === null || event.key === this.storageKey) this.loadFavorite();
  }

  toggleFavorite(): void {
    try {
      const next = localStorage.getItem(this.storageKey) !== '1';
      if (next) localStorage.setItem(this.storageKey, '1');
      else localStorage.removeItem(this.storageKey);
      this.active.set(next);
      this.saveFailed.set(false);
    } catch {
      this.saveFailed.set(true);
    }
  }

  private loadFavorite(): void {
    try {
      this.active.set(localStorage.getItem(this.storageKey) === '1');
    } catch {
      this.active.set(false);
    }
  }
}
