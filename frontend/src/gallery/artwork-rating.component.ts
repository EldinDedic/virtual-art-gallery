import {DecimalPipe} from '@angular/common';
import {Component, computed, inject, input} from '@angular/core';
import {ArtworkRatingsService} from './artwork-ratings.service';

let nextSummaryId = 0;

@Component({
  selector: 'vag-artwork-rating',
  imports: [DecimalPipe],
  template: `
    @let rating = state();
    @let summary = rating.summary;
    @let count = summary.count;
    @let displayedStars = summary.ownStars ?? roundedAverage();
    @let ratingLabel = count ? (summary.average | number:'1.1-1') + ' von 5 Sternen · ' + count +
      (count === 1 ? ' Bewertung' : ' Bewertungen') : 'Noch keine Bewertungen';
    <div class="stars" role="group" [attr.aria-label]="'Sterne vergeben für ' + artworkTitle()"
         [attr.aria-describedby]="summaryId" [attr.title]="ratingLabel">
      @for (value of starValues; track value) {
        <button type="button" [attr.aria-label]="value === 1 ? '1 Stern' : value + ' Sterne'"
                [attr.aria-pressed]="summary.ownStars === value" [attr.aria-disabled]="rating.saving"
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
  private readonly ratings = inject(ArtworkRatingsService);

  protected readonly summaryId = `artwork-rating-summary-${nextSummaryId++}`;
  protected readonly starValues = [1, 2, 3, 4, 5];
  protected readonly state = computed(() => this.ratings.stateFor(this.artworkId())());
  protected readonly roundedAverage = computed(() => Math.round(this.state().summary.average ?? 0));

  protected rate(stars: number): void {
    this.ratings.rate(this.artworkId(), stars);
  }
}
