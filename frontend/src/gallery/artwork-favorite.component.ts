import {Component, computed, inject, input, signal} from '@angular/core';
import {ArtworkFavoritesService} from './artwork-favorites.service';
import {CustomerArtworkInteractions} from './customer-artwork-interactions.service';

@Component({
  selector: 'vag-artwork-favorite',
  template: `
    <button type="button" aria-label="Favorit" title="Favorit merken oder entfernen"
            [disabled]="customer() && (customerState().favoriteSaving || customerInteractions.loadState() !== 'ready')"
            [attr.aria-pressed]="active()" (click)="toggleFavorite()">
      <span class="favorite-heart" aria-hidden="true">{{active() ? '♥' : '♡'}}</span>
    </button>
    @if (customer() && customerState().favoriteError) {
      <span class="favorite-error" role="alert">{{customerState().favoriteError}}</span>
    } @else if (!customer() && saveFailed()) {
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
    .favorite-heart {
      position: relative;
      inset-block-start: .125rem;
      font: 1.375rem/1 Arial, sans-serif;
    }
    .favorite-error {
      position: absolute;
      z-index: 1;
      inset-inline-end: 0;
      inline-size: min(13rem, 100cqw);
      padding: .5rem;
      background: #faf1e3;
      border: 1px solid #946b5f;
    }
  `
})
export class ArtworkFavoriteComponent {
  readonly artworkId = input.required<number>();
  readonly customer = input(false);
  private readonly favorites = inject(ArtworkFavoritesService);
  protected readonly customerInteractions = inject(CustomerArtworkInteractions);

  protected readonly customerState = computed(() => this.customerInteractions.stateFor(this.artworkId()));
  protected readonly active = computed(() => this.customer()
    ? this.customerState().favorite : this.favorites.isFavorite(this.artworkId()));
  protected readonly saveFailed = signal(false);

  protected toggleFavorite(): void {
    if (this.customer()) this.customerInteractions.toggleFavorite(this.artworkId());
    else this.saveFailed.set(!this.favorites.toggle(this.artworkId()));
  }
}
