import {AfterViewInit, DestroyRef, Directive, ElementRef, inject, input, NgZone, signal} from '@angular/core';

@Directive({
  selector: 'header[revealNavigation]',
  host: {
    '[class.reveal-navigation]': 'revealNavigation()',
    '[class.reveal-navigation--scrolled]': 'pastNavigation()',
    '[style.--navigation-height.px]': 'navigationHeight()'
  }
})
export class RevealNavigationDirective implements AfterViewInit {
  readonly revealNavigation = input(false);
  protected readonly navigationHeight = signal(0);
  protected readonly pastNavigation = signal(false);

  private readonly header = inject(ElementRef<HTMLElement>).nativeElement;
  private readonly zone = inject(NgZone);
  private readonly destroyRef = inject(DestroyRef);

  ngAfterViewInit(): void {
    const updateScroll = () => this.pastNavigation.set(window.scrollY >= this.navigationHeight());
    this.zone.runOutsideAngular(() => {
      const events = new AbortController();
      const sizeObserver = new ResizeObserver(() => {
        this.navigationHeight.set(this.header.offsetHeight);
        updateScroll();
      });
      sizeObserver.observe(this.header);
      window.addEventListener('scroll', updateScroll, {passive: true, signal: events.signal});
      this.destroyRef.onDestroy(() => {
        sizeObserver.disconnect();
        events.abort();
      });
    });
  }
}
