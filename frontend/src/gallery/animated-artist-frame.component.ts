import {afterRenderEffect, Component, computed, effect, ElementRef, input, inject, NgZone, signal, untracked, viewChild} from '@angular/core';
import {ArtistFrameAnimationService} from './artist-frame-animation.service';
import {artistFrameSettings as settings} from './artist-frame-settings';

let nextMaskId = 0;

@Component({
  selector: 'vag-animated-artist-frame',
  standalone: true,
  host: {'aria-hidden': 'true', '[attr.data-artist-id]': 'artistId()'},
  styles: [`
    :host { position: absolute; inset: 0; pointer-events: none; }
    svg { position: absolute; display: block; }
  `],
  template: `
    @if (frame(); as frame) {
      @if (box(); as box) {
        <svg [attr.viewBox]="viewBox" focusable="false"
             [style.left.px]="box.left" [style.top.px]="box.top"
             [style.width.px]="box.width" [style.height.px]="box.height"
             [attr.data-state]="frame.complete ? 'complete' : (drawing() ? 'drawing' : 'paused')">
          @if (!frame.complete) {
            <mask [attr.id]="maskId" maskUnits="userSpaceOnUse" maskContentUnits="userSpaceOnUse"
                  [attr.x]="crop.x" [attr.y]="crop.y" [attr.width]="crop.width" [attr.height]="crop.height">
              <path #guide [attr.d]="frame.guide" fill="none" stroke="white" stroke-width="9"
                    pathLength="1" stroke-dasharray="1 2" [attr.stroke-dashoffset]="frame.offset" />
            </mask>
          }
          <image [attr.href]="frame.url" width="210" height="297"
                 [attr.mask]="frame.complete ? null : maskReference" />
        </svg>
      }
    }
  `,
})
export class AnimatedArtistFrameComponent {
  readonly artistId = input.required<number>();
  readonly portrait = input.required<HTMLImageElement>();
  private readonly animation = inject(ArtistFrameAnimationService);
  private readonly zone = inject(NgZone);
  private readonly guide = viewChild<ElementRef<SVGPathElement>>('guide');
  protected readonly crop = settings.crop;
  protected readonly viewBox = `${settings.crop.x} ${settings.crop.y} ${settings.crop.width} ${settings.crop.height}`;
  protected readonly maskId = `artist-ink-${++nextMaskId}`;
  protected readonly maskReference = `url(#${this.maskId})`;
  protected readonly drawing = computed(() => this.animation.isDrawing(this.artistId()));
  protected readonly box = signal<ReturnType<typeof frameBox>>(null);
  protected readonly frame = computed(() => {
    const frame = this.animation.frameFor(this.artistId());
    if (!frame) return undefined;
    return {
      ...settings.frames[frame.variant],
      complete: frame.elapsed === settings.drawMs,
      offset: 1 - frame.elapsed / settings.drawMs,
    };
  });

  constructor() {
    afterRenderEffect({read: onCleanup => {
      const portrait = this.portrait();
      const stopObserving = this.animation.observe(this.artistId(), portrait);
      this.zone.runOutsideAngular(() => {
        const measure = () => this.box.set(frameBox(portrait));
        const resize = new ResizeObserver(measure);
        const listeners = new AbortController();
        portrait.addEventListener('load', measure, {signal: listeners.signal});
        portrait.addEventListener('error', measure, {signal: listeners.signal});
        resize.observe(portrait);
        measure();
        onCleanup(() => {
          listeners.abort();
          resize.disconnect();
          stopObserving();
        });
      });
    }});

    effect(onCleanup => {
      const guide = this.guide();
      if (guide && this.drawing()) {
        const id = this.artistId();
        onCleanup(untracked(() => this.animation.attachGuide(id, guide.nativeElement)));
      }
    });
  }
}

function frameBox(portrait: HTMLImageElement) {
  if (!portrait.naturalWidth || !portrait.naturalHeight || !portrait.clientWidth || !portrait.clientHeight) return null;
  const {crop, aperture, portraitGapPx} = settings;
  const imageScale = Math.min(portrait.clientWidth / portrait.naturalWidth, portrait.clientHeight / portrait.naturalHeight);
  const inkScale = Math.max(
    (portrait.naturalWidth * imageScale + 2 * portraitGapPx) / aperture.width,
    (portrait.naturalHeight * imageScale + 2 * portraitGapPx) / aperture.height,
  );
  return {
    left: portrait.offsetLeft + portrait.clientWidth / 2 - (aperture.x + aperture.width / 2 - crop.x) * inkScale,
    top: portrait.offsetTop + portrait.clientHeight / 2 - (aperture.y + aperture.height / 2 - crop.y) * inkScale,
    width: crop.width * inkScale,
    height: crop.height * inkScale,
  };
}
