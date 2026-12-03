import {DecimalPipe} from '@angular/common';
import {Component, computed, input} from '@angular/core';

export interface ArtworkStatistics {
  artworkId: number;
  average: number | null;
  ratingCount: number;
  favorites: number;
  viewers: number;
}

@Component({
  selector: 'vag-artwork-statistics',
  imports: [DecimalPipe],
  template: `
    @let artwork = statistics();
    @let percentage = favoritePercentage();
    <section aria-label="Kunstwerkstatistik">
      <dl class="metrics">
        <div>
          <dt>Durchschnittliche Sternbewertung</dt>
          <dd class="average">
            <span class="stars" aria-hidden="true">☆☆☆☆☆
              <span class="filled-stars" [style.inline-size.%]="(artwork.average ?? 0) * 20">★★★★★</span>
            </span>
            <span>{{ artwork.average === null ? '–' : (artwork.average | number:'1.1-1') + ' / 5' }}</span>
          </dd>
        </div>
        <div><dt>Sternbewertungen</dt><dd>{{artwork.ratingCount | number}}</dd></div>
        <div>
          <dt>Vergebene Herzen</dt>
          <dd><span class="heart" aria-hidden="true">♡</span> <span>{{artwork.favorites | number}}</span></dd>
        </div>
        <div><dt>Einzelne angemeldete Betrachter</dt><dd>{{artwork.viewers | number}}</dd></div>
      </dl>
      <div class="favorite-rate">
        <span>Favoritenquote</span>
        <strong>{{percentage === null ? '–' : (percentage | number:'1.0-1') + ' %'}}</strong>
      </div>
      @if (percentage !== null) {
        <progress aria-label="Favoritenquote" [value]="percentage" max="100"></progress>
      }
    </section>
  `,
  styles: `
    :host { display: block; min-inline-size: 0; margin-block-end: .75rem; }
    section {
      padding: .625rem .75rem;
      border: 1px solid #d6c9d2;
      border-radius: .5rem;
      background: #fff;
      line-height: 1.3;
    }
    .metrics { display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: .625rem; margin: 0; }
    .metrics > div { display: flex; flex-direction: column-reverse; justify-content: flex-end; gap: .2rem; }
    dt { color: #555; font-size: .8125rem; overflow-wrap: anywhere; }
    dd { margin: 0; font-size: 1.125rem; font-weight: 700; }
    .average { display: flex; flex-wrap: wrap; align-items: baseline; gap: 0 .375rem; }
    .stars {
      position: relative;
      display: inline-block;
      color: #6b5263;
      font: 1rem/1.2 'Segoe UI Symbol', sans-serif;
      white-space: nowrap;
    }
    .filled-stars { position: absolute; inset: 0 auto 0 0; overflow: hidden; color: #3b2233; }
    .heart { color: #872e44; }
    .favorite-rate {
      display: flex;
      flex-wrap: wrap;
      justify-content: space-between;
      gap: .25rem;
      margin-block-start: .625rem;
      padding-block-start: .5rem;
      border-top: 1px solid #d6c9d2;
      font-size: .875rem;
    }
    .favorite-rate strong { color: #872e44; margin-inline-start: auto; }
    progress { display: block; inline-size: 100%; block-size: .5rem; margin-block-start: .25rem; accent-color: #872e44; }
  `
})
export class ArtworkStatisticsComponent {
  readonly statistics = input.required<ArtworkStatistics>();
  protected readonly favoritePercentage = computed(() => {
    const {viewers, favorites} = this.statistics();
    return viewers ? 100 * favorites / viewers : null;
  });
}
