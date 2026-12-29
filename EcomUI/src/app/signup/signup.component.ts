import { Component, OnInit } from '@angular/core';
import { FormGroup, FormBuilder, Validators } from '@angular/forms';
import { Router } from '@angular/router';
import { Actions, ofType } from '@ngrx/effects';
import { Store } from '@ngrx/store';
import { take } from 'rxjs/operators';
import { login, loginFailure } from '../store/auth/auth.actions';
import { AuthService } from '../services/auth/auth.service';
import { GuestCartService } from '../services/cart/guest-cart.service';
import { errorMessage } from '../services/error-message';

@Component({
  selector: 'app-signup',
  templateUrl: './signup.component.html',
  styleUrls: ['./signup.component.scss']
})
export class SignupComponent implements OnInit {
  signupForm!: FormGroup;
  hidePassword = true;
  saving = false;
  error = '';
  readonly itemCount: number;

  constructor(private fb: FormBuilder,
    private authService: AuthService,
    private store: Store,
    private actions$: Actions,
    private router: Router,
    guestCart: GuestCartService) {
    this.itemCount = guestCart.items.length;
  }

  ngOnInit(): void {
    this.signupForm = this.fb.group({
      name:            [null, [Validators.required, Validators.minLength(2)]],
      email:           [null, [Validators.required, Validators.email]],
      password:        [null, [Validators.required, Validators.minLength(8)]],
      confirmPassword: [null, [Validators.required]],
    });
  }

  get passwordsMatch(): boolean {
    return this.signupForm.value.password === this.signupForm.value.confirmPassword;
  }

  showError(field: string): boolean {
    const control = this.signupForm.get(field)!;
    return control.invalid && control.touched;
  }

  togglePasswordVisibility() {
    this.hidePassword = !this.hidePassword;
  }

  onSubmit(): void {
    if (this.saving) return;
    if (this.signupForm.invalid || !this.passwordsMatch) return this.signupForm.markAllAsTouched();
    this.saving = true;
    this.error = '';
    this.authService.register(this.signupForm.value).subscribe({
      next: () => this.signIn(),
      error: err => {
        this.saving = false;
        this.error = err.status === 409
          ? 'An account with this email already exists. Sign in instead.'
          : errorMessage(err, 'Could not create the account. Please try again.');
      }
    });
  }

  /** A new customer goes straight on shopping. If signing in fails, they can do it by hand. */
  private signIn(): void {
    this.actions$.pipe(ofType(loginFailure), take(1))
      .subscribe(() => this.router.navigate(['/login'], { queryParamsHandling: 'preserve' }));
    const { email, password } = this.signupForm.value;
    this.store.dispatch(login({ username: email, password }));
  }
}
