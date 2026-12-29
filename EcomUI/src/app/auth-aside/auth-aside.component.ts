import { Component, OnInit } from '@angular/core';
import { CustomerService } from '../customer/services/customer.service';
import { GuestCartItem, GuestCartService } from '../services/cart/guest-cart.service';

/** Beside the sign-in form: the visitor's own cart as a receipt, or a few products when it is empty. */
@Component({
  selector: 'app-auth-aside',
  templateUrl: './auth-aside.component.html',
  styleUrl: './auth-aside.component.scss'
})
export class AuthAsideComponent implements OnInit {
  items: GuestCartItem[] = [];
  total = 0;
  products: any[] = [];

  constructor(private guestCart: GuestCartService, private customerService: CustomerService) {}

  ngOnInit(): void {
    this.items = this.guestCart.items;
    this.total = this.guestCart.asOrder().amount;
    if (this.items.length) return;
    this.customerService.getAllProducts().subscribe({
      next: (all: any[]) => {
        const seen = new Set<string>();
        this.products = all
          .filter(p => p.imgUrl && p.stockQuantity > 0 && !seen.has(p.categoryName) && seen.add(p.categoryName))
          .slice(0, 4);
      },
      error: () => {} // The form works without this panel
    });
  }
}
