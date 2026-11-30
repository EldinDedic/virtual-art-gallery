import {DecimalPipe} from '@angular/common';
import {HttpClient, HttpErrorResponse} from '@angular/common/http';
import {Component, DestroyRef, inject, input, OnInit, output} from '@angular/core';
import {takeUntilDestroyed} from '@angular/core/rxjs-interop';

interface RatingSummary {
  average: number | null;
  count: number;
  ownStars: number | null;
}

@Component({
  selector: 'vag-artwork-rating',
  imports: [DecimalPipe],
  template: `
    @let count = summary?.count ?? 0;
    @let ratingLabel = count ? (summary?.average | number:'1.1-1') + ' von 5 Sternen · ' + count +
      (count === 1 ? ' Bewertung' : ' Bewertungen') : summary ? 'Noch keine Bewertungen' : 'Bewertung';
    <div class="stars" role="group" aria-label="Sterne vergeben" aria-describedby="artwork-rating-summary"
         [attr.title]="ratingLabel">
      @for (value of starValues; track value) {
        <button type="button" [attr.aria-label]="value === 1 ? '1 Stern' : value + ' Sterne'"
                [disabled]="!summary" [attr.aria-pressed]="summary?.ownStars === value" [attr.aria-disabled]="saving"
                (click)="rate(value)">
          <span aria-hidden="true">{{value <= displayedStars ? '★' : '☆'}}</span>
        </button>
      }
    </div>
    <span id="artwork-rating-summary" class="screen-reader-text">{{ratingLabel}}</span>
    @if (saved) {
      <span class="screen-reader-text" role="status">Deine Bewertung wurde gespeichert.</span>
    }
    @if (error) {
      <div class="rating-error">
        <span role="alert">{{error}}</span>
        @if (!summary) { <button type="button" (click)="load()">Erneut laden</button> }
      </div>
    }
  `,
  styles: `
    :host { display: block; position: relative; }
    .stars { display: flex; }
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
      inline-size: 13rem;
      padding: .5rem;
      background: #faf1e3;
      border: 1px solid #946b5f;
    }
    .rating-error button { margin-block-start: .35rem; }
  `
})
export class ArtworkRatingComponent implements OnInit {
  readonly artworkId = input.required<number>();
  readonly ratingAverageChange = output<number | null>();
  readonly starValues = [1, 2, 3, 4, 5];
  summary: RatingSummary | null = null;
  saving = false;
  saved = false;
  error = '';

  private readonly http = inject(HttpClient);
  private readonly destroyRef = inject(DestroyRef);

  get displayedStars(): number {
    return this.summary?.ownStars ?? Math.round(this.summary?.average ?? 0);
  }

  private get endpoint(): string {
    return `/api/public/artworks/${this.artworkId()}/rating`;
  }

  ngOnInit(): void {
    this.load();
  }

  load(): void {
    this.error = '';
    this.http.get<RatingSummary>(this.endpoint).pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: summary => this.summary = summary,
      error: () => this.error = 'Die Bewertung konnte nicht geladen werden.'
    });
  }

  rate(stars: number): void {
    if (this.saving) return;
    this.saving = true;
    this.saved = false;
    this.error = '';
    this.http.put<RatingSummary>(this.endpoint, {stars}).pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: summary => {
        this.summary = summary;
        this.saved = true;
        this.saving = false;
        this.ratingAverageChange.emit(summary.average);
      },
      error: (response: HttpErrorResponse) => {
        this.saving = false;
        this.error = response.status === 400
          ? 'Erlaube Cookies und öffne die Werkdetails erneut, um zu bewerten.'
          : 'Die Bewertung konnte nicht gespeichert werden. Versuche es erneut.';
      }
    });
  }
}
