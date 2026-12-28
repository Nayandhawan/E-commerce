import { logout } from '../auth/auth.actions';
import { increaseQuantity, loadCartSuccess, quantityChangeFailure } from './cart.actions';
import { cartReducer, initialCartState } from './cart.reducer';

describe('cartReducer', () => {
  it('stops loading when a quantity change is refused', () => {
    const waiting = cartReducer(initialCartState, increaseQuantity({ productId: 1 }));
    expect(waiting.loading).toBeTrue();
    const refused = cartReducer(waiting, quantityChangeFailure({ error: 'Only 1 in stock' }));
    expect(refused.loading).toBeFalse();
    expect(refused.error).toBe('Only 1 in stock');
  });

  it('forgets the cart on logout, so the next user does not see it', () => {
    const filled = cartReducer(initialCartState, loadCartSuccess({ order: { id: 1 }, cartItems: [{ id: 1 }] }));
    expect(cartReducer(filled, logout())).toEqual(initialCartState);
  });
});
