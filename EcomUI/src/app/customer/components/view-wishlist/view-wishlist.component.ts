import { errorMessage } from '../../../services/error-message';
import { Component, ElementRef, OnDestroy, OnInit, ViewChild } from '@angular/core';
import { Store } from '@ngrx/store';
import { Observable } from 'rxjs';
import { CustomerService } from '../../services/customer.service';
import { MessageService } from 'primeng/api';
import { loadWishlist, removeFromWishlist } from '../../../store/wishlist/wishlist.actions';
import { selectWishlistProducts } from '../../../store/wishlist/wishlist.selectors';
import { vault } from '@lucasmarkes/hairline';

@Component({
  selector: 'app-view-wishlist',
  templateUrl: './view-wishlist.component.html',
  styleUrl: './view-wishlist.component.scss'
})
export class ViewWishlistComponent implements OnInit, OnDestroy {

  products$: Observable<any[]>;

  private emptyFigure?: ReturnType<typeof vault>;

  // #wlEmptyFigure sits behind *ngIf="products.length > 0; else empty" and is
  // driven by the async products$ pipe, so it mounts/unmounts on its own
  // schedule - a plain ngAfterViewInit read would race the first emission and
  // miss it. A ViewChild setter fires every time Angular inserts or removes
  // the queried element, which is the only hook that tracks that correctly.
  @ViewChild('wlEmptyFigure') set wlEmptyFigure(ref: ElementRef<HTMLElement> | undefined) {
    this.emptyFigure?.destroy();
    this.emptyFigure = ref && vault(ref.nativeElement, {
      intensity: 0.5,
      theme: 'dark',
      label: 'Empty wishlist — nothing saved yet',
    });
  }

  constructor(
    private store: Store,
    private customerService: CustomerService,
    private messageService: MessageService
  ) {
    this.products$ = this.store.select(selectWishlistProducts);
  }

  ngOnInit() {
    this.store.dispatch(loadWishlist());
  }

  ngOnDestroy() {
    this.emptyFigure?.destroy();
  }

  removeFromWishlist(productId: number) {
    this.store.dispatch(removeFromWishlist({ productId }));
  }

  moveToCart(productId: number) {
    this.customerService.addToCart(productId).subscribe({
      next: () => this.messageService.add({ severity: 'success', summary: 'Success', detail: 'Added to cart!', life: 2000 }),
      error: (err) => this.messageService.add({ severity: 'error', summary: 'Error', detail: errorMessage(err, 'Could not add to cart'), life: 4000 })
    });
  }
}
