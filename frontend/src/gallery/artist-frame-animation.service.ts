import {DOCUMENT} from '@angular/common';
import {DestroyRef, inject, Injectable, NgZone, signal} from '@angular/core';
import {artistFrameSettings as settings} from './artist-frame-settings';

type Frame = {variant: number; elapsed: number};
type Draw = {artistId: number; frame: Frame};
type Wait = {kind: 'gap' | 'hold'; remaining: number};

@Injectable({providedIn: 'root'})
export class ArtistFrameAnimationService {
  private readonly document = inject(DOCUMENT);
  private readonly zone = inject(NgZone);
  private readonly destroyRef = inject(DestroyRef);
  private readonly window = this.document.defaultView!;
  private readonly motion = this.window.matchMedia('(prefers-reduced-motion: reduce)');
  private readonly cards = new Map<Element, number>();
  private readonly inViewport = new Set<number>();
  private readonly guides = new Map<number, SVGPathElement>();
  private readonly observer = this.zone.runOutsideAngular(() => new IntersectionObserver(entries => {
    for (const entry of entries) {
      const artistId = this.cards.get(entry.target);
      if (artistId === undefined) continue;
      if (entry.isIntersecting && entry.intersectionRatio > 0) this.inViewport.add(artistId);
      else this.inViewport.delete(artistId);
    }
    this.reconcile();
  }));
  private readonly motionPreference = signal(this.motion.matches);
  readonly reducedMotion = this.motionPreference.asReadonly();
  private readonly positions = signal<ReadonlyMap<number, number>>(new Map());
  private readonly frames = signal<ReadonlyMap<number, Frame>>(new Map());
  private readonly drawing = signal<Draw | null>(null);
  private order: readonly number[] = [];
  private open = false;
  private covered = false;
  private playback?: Animation;
  private wait?: Wait;
  private timer?: number;
  private waitStartedAt = 0;

  constructor() {
    const listeners = new AbortController();
    this.zone.runOutsideAngular(() => {
      this.document.addEventListener('visibilitychange', () => this.reconcile(), {signal: listeners.signal});
      this.motion.addEventListener('change', event => {
        this.motionPreference.set(event.matches);
        this.reconcile();
      }, {signal: listeners.signal});
    });
    this.destroyRef.onDestroy(() => {
      this.close();
      listeners.abort();
      this.observer.disconnect();
    });
  }

  frameFor(artistId: number): Frame | undefined {
    const position = this.positions().get(artistId);
    if (!settings.enabled || position === undefined) return undefined;
    if (this.reducedMotion()) return {variant: position % settings.frames.length, elapsed: settings.drawMs};
    return this.frames().get(artistId);
  }

  isDrawing(artistId: number): boolean {
    return !this.reducedMotion() && this.drawing()?.artistId === artistId;
  }

  showCatalog(catalog: readonly number[], visible: readonly number[]): void {
    const positions = new Map(catalog.map((id, index) => [id, index]));
    const draw = this.drawing();
    if (draw && !positions.has(draw.artistId)) this.suspendDraw();
    this.frames.update(frames => new Map([...frames].filter(([id]) => positions.has(id))));
    this.positions.set(positions);
    if (this.wait?.kind === 'hold' && !this.catalogComplete()) this.clearWait();
    if (!catalog.length) this.clearWait();
    this.open = true;
    this.setVisibleOrder(visible);
  }

  setVisibleOrder(visible: readonly number[]): void {
    this.order = visible;
    const draw = this.drawing();
    if (draw && !visible.includes(draw.artistId)) this.suspendDraw();
    this.reconcile();
  }

  close(): void {
    this.open = false;
    this.covered = false;
    this.reconcile();
    // Drop references to the old view's drawing surface while preserving its elapsed time.
    const draw = this.drawing();
    if (draw) this.releasePlayback(draw);
  }

  setCovered(covered: boolean): void {
    this.covered = covered;
    this.reconcile();
  }

  observe(artistId: number, portrait: HTMLImageElement): () => void {
    this.cards.set(portrait, artistId);
    this.observer.observe(portrait);
    return () => {
      this.observer.unobserve(portrait);
      this.cards.delete(portrait);
      this.inViewport.delete(artistId);
      this.reconcile();
    };
  }

  attachGuide(artistId: number, path: SVGPathElement): () => void {
    this.guides.set(artistId, path);
    this.reconcile();
    return () => {
      if (this.guides.get(artistId) !== path) return;
      const draw = this.drawing();
      if (draw?.artistId === artistId) this.releasePlayback(draw);
      this.guides.delete(artistId);
    };
  }

  private reconcile(): void {
    if (!this.open || this.covered || !settings.enabled || this.reducedMotion() || this.document.hidden) {
      this.playback?.pause();
      this.pauseWait();
      return;
    }
    if (this.wait) {
      if (this.order.some(id => this.inViewport.has(id))) this.resumeWait(this.wait);
      else this.pauseWait();
      return;
    }
    const draw = this.drawing();
    if (draw) {
      this.reconcilePlayback(draw);
      return;
    }
    if (this.catalogComplete()) {
      this.beginWait('hold');
      return;
    }
    const next = this.order.find(id => this.frames().get(id)?.elapsed !== settings.drawMs);
    if (next === undefined) return;
    const position = this.positions().get(next);
    if (position === undefined) return;
    const frame = this.frames().get(next) ?? {variant: position % settings.frames.length, elapsed: 0};
    this.saveFrame(next, frame);
    this.drawing.set({artistId: next, frame});
  }

  private reconcilePlayback(draw: Draw): void {
    const path = this.guides.get(draw.artistId);
    if (!path || !this.inViewport.has(draw.artistId)) {
      this.playback?.pause();
      return;
    }
    if (!this.playback) {
      this.zone.runOutsideAngular(() => {
        const playback = path.animate([{strokeDashoffset: '1'}, {strokeDashoffset: '0'}],
          {duration: settings.drawMs, fill: 'both'});
        this.playback = playback;
        playback.currentTime = draw.frame.elapsed;
        playback.onfinish = () => {
          if (this.playback !== playback) return;
          this.releasePlayback(draw);
          this.saveFrame(draw.artistId, {...draw.frame, elapsed: settings.drawMs});
          this.drawing.set(null);
          this.beginWait(this.catalogComplete() ? 'hold' : 'gap');
        };
      });
    } else if (this.playback.playState === 'paused') {
      this.playback.play();
    }
  }

  private suspendDraw(): void {
    const draw = this.drawing();
    if (!draw) return;
    this.releasePlayback(draw);
    this.drawing.set(null);
  }

  private releasePlayback(draw: Draw): void {
    const playback = this.playback;
    if (!playback) return;
    this.playback = undefined;
    const elapsed = typeof playback.currentTime === 'number' ? playback.currentTime : draw.frame.elapsed;
    const frame = {...draw.frame, elapsed};
    this.saveFrame(draw.artistId, frame);
    this.drawing.set({...draw, frame});
    playback.onfinish = null;
    playback.cancel();
  }

  private saveFrame(id: number, frame: Frame): void {
    this.frames.update(frames => new Map(frames).set(id, frame));
  }

  private catalogComplete(): boolean {
    const positions = this.positions();
    return positions.size > 0 && [...positions.keys()].every(id => this.frames().get(id)?.elapsed === settings.drawMs);
  }

  private beginWait(kind: Wait['kind']): void {
    this.wait = {kind, remaining: kind === 'gap' ? settings.gapMs : settings.holdMs};
    this.reconcile();
  }

  private resumeWait(wait: Wait): void {
    if (this.timer !== undefined) return;
    this.waitStartedAt = this.window.performance.now();
    this.timer = this.zone.runOutsideAngular(() => this.window.setTimeout(() => {
      this.timer = undefined;
      this.wait = undefined;
      if (wait.kind === 'hold') this.frames.set(new Map());
      this.reconcile();
    }, wait.remaining));
  }

  private pauseWait(): void {
    if (this.timer === undefined || !this.wait) return;
    this.window.clearTimeout(this.timer);
    this.timer = undefined;
    this.wait.remaining = Math.max(0, this.wait.remaining - (this.window.performance.now() - this.waitStartedAt));
  }

  private clearWait(): void {
    this.pauseWait();
    this.wait = undefined;
  }
}
