import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { CustomerService } from './customer/services/customer.service';
import { GuestCartService } from './services/cart/guest-cart.service';
import { environment } from '../environments/environment';

describe('Guest cart', () => {
  const api = environment.apiUrl + 'api/customer/';
  const lamp = { id: 9, name: 'Lamp', price: 500, stockQuantity: 2, categoryId: 1 };
  let shop: CustomerService, cart: GuestCartService, http: HttpTestingController;

  beforeEach(() => {
    localStorage.clear();
    TestBed.configureTestingModule({ providers: [provideHttpClient(), provideHttpClientTesting()] });
    shop = TestBed.inject(CustomerService);
    cart = TestBed.inject(GuestCartService);
    http = TestBed.inject(HttpTestingController);
  });
  afterEach(() => { http.verify(); localStorage.clear(); });

  const add = (productDto: any, variantList: any[] = [], variantId?: number) => {
    let error: any;
    shop.addToCart(String(productDto.id), variantId).subscribe({ error: e => error = e });
    http.expectOne(api + 'products/' + productDto.id).flush({ productDto, variantList });
    return error;
  };
  const signIn = () => {
    localStorage.setItem('ecom-token', 'token');
    localStorage.setItem('ecom-user', JSON.stringify({ userId: 7, role: 'CUSTOMER' }));
  };

  it('adds a product once and stops at the stock', () => {
    expect(add(lamp)).toBeUndefined();
    expect(add(lamp).status).toBe(409);
    shop.increaseProductQuantity(9).subscribe();
    let refused: any;
    shop.increaseProductQuantity(9).subscribe({ error: e => refused = e });
    expect(refused.error.message).toBe('Only 2 in stock');
    expect(cart.asOrder().amount).toBe(1000);
    shop.removeFromCart(9).subscribe();
    expect(cart.items).toEqual([]);
  });

  it('asks for an option and refuses sold-out products', () => {
    const sizes = [{ id: 3, size: 'M', stockQuantity: 1 }];
    expect(add(lamp, sizes).error.message).toContain('choose an option');
    expect(add(lamp, sizes, 3)).toBeUndefined();
    expect(cart.items[0].variantLabel).toBe('M');
    expect(add({ ...lamp, id: 10, stockQuantity: 0 }).error.message).toContain('out of stock');
  });

  it('follows price changes and drops products that are gone', () => {
    add(lamp);
    add({ ...lamp, id: 10 });
    let order: any;
    shop.getCartByUserId().subscribe(o => order = o);
    http.expectOne(api + 'products').flush([{ ...lamp, price: 450 }]);
    expect(order.amount).toBe(450);
    expect(order.cartItems.length).toBe(1);
  });

  it('moves into the account after signing in, without sending prices', () => {
    add(lamp);
    signIn();
    let order: any;
    shop.getCartByUserId().subscribe(o => order = o);
    const merge = http.expectOne(api + 'cart/merge');
    expect(merge.request.body).toEqual([{ productId: 9, variantId: null, quantity: 1 }]);
    merge.flush(['Only 1 of Lamp in stock']);
    http.expectOne(api + 'cart/7').flush({ amount: 500 });
    expect(order).toEqual({ amount: 500, mergeProblems: ['Only 1 of Lamp in stock'] });
    expect(cart.items).toEqual([]);
  });

  it('keeps the items when moving them fails', () => {
    add(lamp);
    signIn();
    shop.getCartByUserId().subscribe();
    http.expectOne(api + 'cart/merge').flush('', { status: 500, statusText: 'Error' });
    http.expectOne(api + 'cart/7').flush({});
    expect(cart.items.length).toBe(1);
  });
});
