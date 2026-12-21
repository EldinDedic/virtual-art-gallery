import {Component, ElementRef, OnDestroy, output, signal, viewChild} from '@angular/core';

@Component({
  selector: 'vag-qr-camera',
  host: {'(document:visibilitychange)': 'onVisibilityChange()'},
  template: `
    <video #video muted playsinline aria-label="Kameravorschau"></video>
    <p role="status">{{message()}}</p>
    <button type="button" (click)="cancelled.emit()">Scanner schließen</button>
  `,
  styles: `
    :host { display: block; text-align: center; }
    video { display: block; margin: auto; width: min(100%, 24rem); max-height: 45vh; background: #28252b; border-radius: .6rem; }
    p { margin: .6rem 0; }
  `
})
export class QrCameraComponent implements OnDestroy {
  readonly scanned = output<string>();
  readonly cancelled = output<void>();
  private readonly video = viewChild.required<ElementRef<HTMLVideoElement>>('video');
  protected readonly message = signal('Kamerazugriff erlauben und den QR-Code ins Bild halten.');
  private stream?: MediaStream;
  private timer?: number;
  private closed = false;

  async ngAfterViewInit(): Promise<void> {
    if (!window.isSecureContext || !navigator.mediaDevices?.getUserMedia) {
      this.message.set('Für die Kamera bitte VAG über HTTPS oder auf diesem Gerät über localhost öffnen.');
      return;
    }
    try {
      const stream = await navigator.mediaDevices.getUserMedia({
        audio: false, video: {facingMode: {ideal: 'environment'}, width: {ideal: 1280}}
      });
      if (this.closed) {
        stream.getTracks().forEach(track => track.stop());
        return;
      }
      this.stream = stream;
      const video = this.video().nativeElement;
      video.srcObject = stream;
      await video.play();
      const decode = (await import('jsqr')).default;
      const canvas = document.createElement('canvas');
      const context = canvas.getContext('2d', {willReadFrequently: true});
      if (!context) throw new Error();
      const readFrame = () => {
        if (this.closed) return;
        if (video.readyState >= 2 && video.videoWidth && video.videoHeight) {
          const scale = Math.min(1, 960 / Math.max(video.videoWidth, video.videoHeight));
          canvas.width = Math.round(video.videoWidth * scale);
          canvas.height = Math.round(video.videoHeight * scale);
          context.drawImage(video, 0, 0, canvas.width, canvas.height);
          const pixels = context.getImageData(0, 0, canvas.width, canvas.height);
          const result = decode(pixels.data, pixels.width, pixels.height, {inversionAttempts: 'dontInvert'});
          if (result) {
            this.stop();
            this.scanned.emit(result.data);
            return;
          }
        }
        this.timer = window.setTimeout(readFrame, 160);
      };
      readFrame();
    } catch {
      this.stop();
      this.message.set('Kamera nicht verfügbar. Bitte Berechtigung und Kamera prüfen und den Scanner erneut öffnen.');
    }
  }

  protected onVisibilityChange(): void {
    if (document.hidden) this.cancelled.emit();
  }

  private stop(): void {
    this.closed = true;
    window.clearTimeout(this.timer);
    this.stream?.getTracks().forEach(track => track.stop());
  }

  ngOnDestroy(): void {
    this.stop();
  }
}
