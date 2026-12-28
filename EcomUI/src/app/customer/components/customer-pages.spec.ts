import { FormBuilder } from '@angular/forms';
import { of } from 'rxjs';
import { PlaceOrderComponent } from './place-order/place-order.component';
import { ReviewOrderedProductComponent } from './review-ordered-product/review-ordered-product.component';
import { ViewOrderedProductsComponent } from './view-ordered-products/view-ordered-products.component';

describe('Customer pages', () => {
  const route = { snapshot: { params: { orderId: 5, productId: 9 } } } as any;
  const messages = jasmine.createSpyObj('MessageService', ['add']);
  const router = jasmine.createSpyObj('Router', ['navigateByUrl']);

  it('lists the items of an order', () => {
    const service = { getOrderedProducts: () => of({ orderAmount: 500, productDtoList: [{ id: 9, name: 'Lamp', imgUrl: '/lamp.jpg' }] }) };
    const page = new ViewOrderedProductsComponent(route, service as any);
    page.ngOnInit();
    expect(page.totalAmount).toBe(500);
    expect(page.orderedProductDetailsList[0]).toEqual(jasmine.objectContaining({ id: 9, name: 'Lamp', processedImg: '/lamp.jpg' }));
  });

  it('posts a review without a photo', () => {
    const service = jasmine.createSpyObj('CustomerService', { giveReview: of({}) });
    const page = new ReviewOrderedProductComponent(new FormBuilder(), messages, service, router, route);
    page.ngOnInit();
    page.reviewForm.setValue({ rating: 5, description: 'Good' });
    page.submitForm();
    const sent: FormData = service.giveReview.calls.mostRecent().args[0];
    expect(sent.has('img')).toBeFalse();
    expect(sent.get('productId')).toBe('9');
  });

  it('sends the address before payment and only the payment proof after it', () => {
    let checkout: any;
    (window as any).Razorpay = function (options: any) { checkout = options; this.open = () => {}; };
    const service = jasmine.createSpyObj('CustomerService', {
      getSavedAddresses: of([]), getUserProfile: of({}), updateUserProfile: of({}), placeOrder: of({}),
      createPaymentOrder: of({ keyId: 'key', amount: 500, razorpayOrderId: 'order_1' }),
    });
    const store = jasmine.createSpyObj('Store', ['dispatch']);
    const page = new PlaceOrderComponent(new FormBuilder(), messages, service, router, store);
    page.ngOnInit();
    page.orderForm.patchValue({ street: '1 Road', city: 'Pune', state: 'MH', zipCode: '411001' });
    page.placeOrder();
    expect(service.createPaymentOrder).toHaveBeenCalledWith(jasmine.objectContaining({ street: '1 Road', zipCode: '411001' }));
    expect(checkout.amount).toBe(50000);

    checkout.handler({ razorpay_order_id: 'order_1', razorpay_payment_id: 'pay_1', razorpay_signature: 'sig' });
    expect(service.placeOrder).toHaveBeenCalledWith({ razorpayOrderId: 'order_1', razorpayPaymentId: 'pay_1', razorpaySignature: 'sig' });
  });
});
