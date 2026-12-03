import {DecimalPipe} from '@angular/common';
import {Component, computed, inject, input} from '@angular/core';
import {ArtworkRatingsService} from './artwork-ratings.service';
import {CustomerArtworkInteractions} from './customer-artwork-interactions.service';

let nextSummaryId = 0;

@Component({
  selector: 'vag-artwork-rating',
  imports: [DecimalPipe],
  template: `
    @let rating = state();
    @let displayedStars = roundedStars();
    @let ratingLabel = customer()
      ? (rating.ownStars ? 'Deine Bewertung: ' + rating.ownStars + ' von 5 Sternen' : 'Du hast dieses Werk noch nicht bewertet.')
      : (rating.count ? (rating.average | number:'1.1-1') + ' von 5 Sternen · ' + rating.count +
        (rating.count === 1 ? ' Bewertung' : ' Bewertungen') : 'Noch keine Bewertungen');
    <div class="stars" role="group" [attr.aria-label]="'Sterne vergeben für ' + artworkTitle()"
         [attr.aria-describedby]="summaryId" [attr.title]="ratingLabel">
      @for (value of starValues; track value) {
        <button type="button" [attr.aria-label]="value === 1 ? '1 Stern' : value + ' Sterne'"
                [attr.aria-pressed]="rating.ownStars === value" [attr.aria-disabled]="rating.saving"
                (click)="rate(value)">
          <span aria-hidden="true">{{value <= displayedStars ? '★' : '☆'}}</span>
        </button>
      }
    </div>
    <span [id]="summaryId" class="screen-reader-text">{{ratingLabel}}</span>
    @if (rating.saved) {
      <span class="screen-reader-text" role="status">Deine Bewertung wurde gespeichert.</span>
    }
    @if (rating.error) {
      <div class="rating-error" role="alert">{{rating.error}}</div>
    }
  `,
  styles: `
    :host { display: block; position: relative; }
    .stars { display: flex; column-gap: var(--artwork-rating-gap, 0px); }
    .stars button {
      display: grid;
      place-items: center;
      inline-size: var(--artwork-action-size, 2.75rem);
      min-block-size: 2.75rem;
      padding: 0;
      background: transparent;
      color: #76546b;
      font-size: 1.15rem;
    }
    .stars button:hover, .stars button:focus-visible { background: #f3e8dc; }
    .stars button[aria-disabled="true"] { cursor: wait; }
    .screen-reader-text { position: absolute; inline-size: 1px; block-size: 1px; overflow: hidden; clip-path: inset(50%); }
    .rating-error {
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
export class ArtworkRatingComponent {
  readonly artworkId = input.required<number>();
  readonly artworkTitle = input.required<string>();
  readonly customer = input(false);
  private readonly ratings = inject(ArtworkRatingsService);
  private readonly customerInteractions = inject(CustomerArtworkInteractions);

  protected readonly summaryId = `artwork-rating-summary-${nextSummaryId++}`;
  protected readonly starValues = [1, 2, 3, 4, 5];
  protected readonly state = computed(() => {
    const id = this.artworkId();
    if (this.customer()) {
      const state = this.customerInteractions.stateFor(id);
      return {
        ownStars: state.stars, average: null, count: 0,
        saving: state.ratingSaving || this.customerInteractions.loadState() !== 'ready',
        saved: state.ratingSaved, error: state.ratingError
      };
    }
    const {summary, saving, saved, error} = this.ratings.stateFor(id)();
    return {...summary, saving, saved, error};
  });
  protected readonly roundedStars = computed(() => {
    const {ownStars, average} = this.state();
    return ownStars ?? Math.round(average ?? 0);
  });

  protected rate(stars: number): void {
    if (this.customer()) this.customerInteractions.rate(this.artworkId(), stars);
    else this.ratings.rate(this.artworkId(), stars);
  }
}
