import { Injectable } from '@angular/core';

const KEY = 'sk_guest_cart';

export interface GuestCartItem {
  id: number;
  productId: number;
  variantId: number | null;
  variantLabel: string | null;
  productName: string;
  imgUrl: string | null;
  categoryId: number;
  price: number;
  stock: number;
  quantity: number;
}

/**
 * The cart of a visitor who has not signed in, kept in their browser.
 * It is only a wish list: the server checks prices and stock again when it moves into an account.
 */
@Injectable({ providedIn: 'root' })
export class GuestCartService {

  get items(): GuestCartItem[] {
    try {
      const saved = JSON.parse(localStorage.getItem(KEY) ?? '[]');
      return Array.isArray(saved) ? saved : [];
    } catch {
      return [];
    }
  }

  has(productId: any): boolean {
    return this.items.some(i => i.productId === Number(productId));
  }

  add(product: any, variant?: any): void {
    this.save([...this.items, {
      id: product.id,
      productId: product.id,
      variantId: variant?.id ?? null,
      variantLabel: variant ? [variant.size, variant.colour].filter(Boolean).join(' / ') : null,
      productName: product.name,
      imgUrl: product.imgUrl ?? null,
      categoryId: product.categoryId,
      price: product.price,
      stock: (variant ?? product).stockQuantity ?? 0,
      quantity: 1,
    }]);
  }

  setQuantity(productId: any, quantity: number): void {
    this.save(this.items.map(i => i.productId === Number(productId) ? { ...i, quantity } : i));
  }

  remove(productId: any): void {
    this.save(this.items.filter(i => i.productId !== Number(productId)));
  }

  clear(): void {
    localStorage.removeItem(KEY);
  }

  /** Follows price and stock changes, and drops products that are no longer sold. */
  refresh(products: any[]): void {
    const current = new Map(products.map(p => [p.id, p]));
    this.save(this.items.filter(i => current.has(i.productId)).map(i => {
      const p = current.get(i.productId);
      return { ...i, price: p.price, productName: p.name, stock: i.variantId ? i.stock : p.stockQuantity ?? 0 };
    }));
  }

  /** The same shape as the server's cart, so the cart page works for both. */
  asOrder(): any {
    const cartItems = this.items;
    const total = cartItems.reduce((sum, i) => sum + i.price * i.quantity, 0);
    return { cartItems, totalAmount: total, amount: total, discount: 0 };
  }

  private save(items: GuestCartItem[]): void {
    localStorage.setItem(KEY, JSON.stringify(items));
  }
}
