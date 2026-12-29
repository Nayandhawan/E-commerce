import { HttpClient, HttpHeaders } from '@angular/common/http';
import { Injectable } from '@angular/core';
import { Observable, defer, of, throwError } from 'rxjs';
import { catchError, map, switchMap, tap } from 'rxjs/operators';
import { UserStorageService } from '../../services/storage/user-storage.service';
import { GuestCartItem, GuestCartService } from '../../services/cart/guest-cart.service';
import { environment } from '../../../environments/environment';

@Injectable({
  providedIn: 'root'
})
export class CustomerService {

  constructor(private http: HttpClient, private guestCart: GuestCartService) { }

  private get isGuest(): boolean {
    return !UserStorageService.isCustomerLoggedIn();
  }

  getAllProducts(): Observable<any> {
    return this.http.get(environment.apiUrl + 'api/customer/products', {
      headers: this.createAuthorizationHeader(),
    });
  }

  getAllProductsByName(name: any): Observable<any> {
    return this.http.get(environment.apiUrl + `api/customer/products/search?name=${encodeURIComponent(name)}`, {
      headers: this.createAuthorizationHeader(),
    });
  }

  addToCart(productId: any, variantId?: number): Observable<any> {
    if (this.isGuest) return this.addToGuestCart(productId, variantId);
    return this.http.post(environment.apiUrl + `api/customer/cart`, { productId, variantId }, {
      headers: this.createAuthorizationHeader(),
    });
  }

  getCartByUserId(): Observable<any> {
    if (this.isGuest) return this.getGuestCart();
    const userId = UserStorageService.getUserId();
    const cart$ = this.http.get(environment.apiUrl + `api/customer/cart/${userId}`, {
      headers: this.createAuthorizationHeader(),
    });
    if (!this.guestCart.items.length) return cart$;
    return this.moveGuestCartToAccount().pipe(
      switchMap(mergeProblems => cart$.pipe(map(cart => ({ ...cart, mergeProblems })))));
  }

  /** If this fails, the items stay in the browser and are tried again the next time the cart loads. */
  private moveGuestCartToAccount(): Observable<string[]> {
    const lines = this.guestCart.items.map(({ productId, variantId, quantity }) => ({ productId, variantId, quantity }));
    return this.http.post<string[]>(environment.apiUrl + 'api/customer/cart/merge', lines, {
      headers: this.createAuthorizationHeader(),
    }).pipe(
      tap(() => this.guestCart.clear()),
      catchError(() => of(['We could not move your earlier items into your cart yet. We will try again.'])));
  }

  private getGuestCart(): Observable<any> {
    if (!this.guestCart.items.length) return of(this.guestCart.asOrder());
    return this.getAllProducts().pipe(map(products => {
      this.guestCart.refresh(products);
      return this.guestCart.asOrder();
    }));
  }

  private addToGuestCart(productId: any, variantId?: number): Observable<any> {
    return this.getProductDetailById(productId).pipe(switchMap(({ productDto, variantList }) => {
      if (this.guestCart.has(productId)) return throwError(() => ({ status: 409 }));
      const variant = (variantList ?? []).find((v: any) => v.id === variantId);
      if (variantList?.length && !variant) return this.refuse(`Please choose an option for ${productDto.name}`);
      if (!((variant ?? productDto).stockQuantity > 0)) return this.refuse(`${productDto.name} is out of stock`);
      this.guestCart.add(productDto, variant);
      return of(null);
    }));
  }

  private changeGuestQuantity(productId: any, change: number): Observable<any> {
    return defer(() => {
      const item = this.guestCart.items.find((i: GuestCartItem) => i.productId === Number(productId));
      if (!item) return this.refuse('This product is not in your cart');
      if (change > 0 && item.quantity >= item.stock) return this.refuse(`Only ${item.stock} in stock`);
      this.guestCart.setQuantity(productId, Math.max(1, item.quantity + change));
      return of(null);
    });
  }

  private refuse(message: string): Observable<never> {
    return throwError(() => ({ status: 400, error: { message } }));
  }

  applyCoupon(code: any): Observable<any> {
    const userId = UserStorageService.getUserId();
    return this.http.post(environment.apiUrl + `api/customer/cart/${userId}/coupon?code=${encodeURIComponent(code)}`, {}, {
      headers: this.createAuthorizationHeader(),
    });
  }

  placeOrder(orderDto: any): Observable<any> {
    return this.http.post(environment.apiUrl + `api/customer/cart/place-order`, orderDto, {
      headers: this.createAuthorizationHeader(),
    });
  }

  getAvailableCoupons(): Observable<any[]> {
    return this.http.get<any[]>(environment.apiUrl + `api/customer/coupons`, {
      headers: this.createAuthorizationHeader(),
    });
  }

  removeCoupon(): Observable<any> {
    return this.http.delete(environment.apiUrl + `api/customer/cart/coupon`, {
      headers: this.createAuthorizationHeader(),
    });
  }

  /** The server works out the amount from the stored cart. */
  createPaymentOrder(delivery: any): Observable<any> {
    return this.http.post(environment.apiUrl + `api/payment/create-order`, delivery, {
      headers: this.createAuthorizationHeader(),
    });
  }

  getOrdersByUserId(): Observable<any> {
    const userId = UserStorageService.getUserId();
    return this.http.get(environment.apiUrl + `api/customer/cart/${userId}/orders`, {
      headers: this.createAuthorizationHeader(),
    });
  }

  getOrderedProducts(orderId: number): Observable<any> {
    return this.http.get(environment.apiUrl + `api/customer/cart/order/${orderId}`, {
      headers: this.createAuthorizationHeader(),
    });
  }

  cancelOrder(orderId: number): Observable<any> {
    const userId = UserStorageService.getUserId();
    return this.http.patch(environment.apiUrl + `api/customer/cart/order/${orderId}/cancel?userId=${userId}`, {}, {
      headers: this.createAuthorizationHeader(),
    });
  }

  requestReturn(orderId: number, reason: string): Observable<any> {
    const userId = UserStorageService.getUserId();
    return this.http.patch(environment.apiUrl + `api/customer/cart/order/${orderId}/return?userId=${userId}&reason=${encodeURIComponent(reason)}`, {}, {
      headers: this.createAuthorizationHeader(),
    });
  }

  giveReview(reviewDto: any): Observable<any> {
    return this.http.post(environment.apiUrl + `api/customer/reviews`, reviewDto, {
      headers: this.createAuthorizationHeader(),
    });
  }

  increaseProductQuantity(productId: any): Observable<any> {
    if (this.isGuest) return this.changeGuestQuantity(productId, 1);
    return this.http.put(environment.apiUrl + `api/customer/cart/increase`, { productId }, {
      headers: this.createAuthorizationHeader(),
    });
  }

  descreaseProductQuantity(productId: any): Observable<any> {
    if (this.isGuest) return this.changeGuestQuantity(productId, -1);
    return this.http.put(environment.apiUrl + `api/customer/cart/decrease`, { productId }, {
      headers: this.createAuthorizationHeader(),
    });
  }

  removeFromCart(productId: any): Observable<any> {
    if (this.isGuest) return defer(() => of(this.guestCart.remove(productId)));
    const userId = UserStorageService.getUserId();
    return this.http.delete(environment.apiUrl + `api/customer/cart/${userId}/${productId}`, {
      headers: this.createAuthorizationHeader(),
    });
  }

  getProductDetailById(productId: number): Observable<any> {
    return this.http.get(environment.apiUrl + `api/customer/products/${productId}`, {
      headers: this.createAuthorizationHeader(),
    });
  }

  getRelatedProducts(productId: number, category: string): Observable<any[]> {
    return this.http.get<any[]>(
      environment.apiUrl + `api/customer/products/${productId}/related?category=${encodeURIComponent(category)}`,
      { headers: this.createAuthorizationHeader() }
    );
  }

  getProductImages(productId: number): Observable<any[]> {
    return this.http.get<any[]>(environment.apiUrl + `api/customer/products/${productId}/images`, {
      headers: this.createAuthorizationHeader(),
    });
  }

  getSavedAddresses(): Observable<any[]> {
    const userId = UserStorageService.getUserId();
    return this.http.get<any[]>(environment.apiUrl + `api/customer/addresses/${userId}`, {
      headers: this.createAuthorizationHeader(),
    });
  }

  addSavedAddress(dto: any): Observable<any> {
    const userId = UserStorageService.getUserId();
    return this.http.post(environment.apiUrl + `api/customer/addresses/${userId}`, dto, {
      headers: this.createAuthorizationHeader(),
    });
  }

  deleteSavedAddress(addressId: number): Observable<any> {
    const userId = UserStorageService.getUserId();
    return this.http.delete(environment.apiUrl + `api/customer/addresses/${userId}/${addressId}`, {
      headers: this.createAuthorizationHeader(),
    });
  }

  setDefaultAddress(addressId: number): Observable<any> {
    const userId = UserStorageService.getUserId();
    return this.http.patch(environment.apiUrl + `api/customer/addresses/${userId}/${addressId}/default`, {}, {
      headers: this.createAuthorizationHeader(),
    });
  }

  checkStockSubscription(productId: number): Observable<{ subscribed: boolean }> {
    const userId = UserStorageService.getUserId();
    return this.http.get<{ subscribed: boolean }>(
      environment.apiUrl + `api/customer/products/${productId}/notify/${userId}`,
      { headers: this.createAuthorizationHeader() }
    );
  }

  subscribeToStock(productId: number): Observable<any> {
    const userId = UserStorageService.getUserId();
    return this.http.post(environment.apiUrl + `api/customer/products/${productId}/notify/${userId}`, {}, {
      headers: this.createAuthorizationHeader(),
    });
  }

  unsubscribeFromStock(productId: number): Observable<any> {
    const userId = UserStorageService.getUserId();
    return this.http.delete(environment.apiUrl + `api/customer/products/${productId}/notify/${userId}`, {
      headers: this.createAuthorizationHeader(),
    });
  }

  addProductToWishlist(wishlistDto: any): Observable<any> {
    const userId = wishlistDto.userId;
    const productId = wishlistDto.productId;
    return this.http.post(environment.apiUrl + `api/customer/wishlist/${userId}/${productId}`, {}, {
      headers: this.createAuthorizationHeader(),
    });
  }

  removeFromWishlist(productId: any): Observable<any> {
    const userId = UserStorageService.getUserId();
    return this.http.delete(environment.apiUrl + `api/customer/wishlist/${userId}/${productId}`, {
      headers: this.createAuthorizationHeader(),
    });
  }

  getWishlistByUserId(): Observable<any> {
    if (this.isGuest) return of([]);
    const userId = UserStorageService.getUserId();
    return this.http.get(environment.apiUrl + `api/customer/wishlist/${userId}`, {
      headers: this.createAuthorizationHeader(),
    });
  }

  getUserProfile(userId: number): Observable<any> {
    return this.http.get(environment.apiUrl + `api/customer/profile/${userId}`, {
      headers: this.createAuthorizationHeader(),
    });
  }

  updateUserProfile(userId: number, data: any): Observable<any> {
    return this.http.put(environment.apiUrl + `api/customer/profile/${userId}`, data, {
      headers: this.createAuthorizationHeader(),
    });
  }

  private createAuthorizationHeader(): HttpHeaders {
    const token = UserStorageService.getToken();
    return token ? new HttpHeaders().set('Authorization', 'Bearer ' + token) : new HttpHeaders();
  }
}
