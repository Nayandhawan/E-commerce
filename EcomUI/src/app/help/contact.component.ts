import { Component, inject } from '@angular/core';
import { FormBuilder, Validators } from '@angular/forms';
import { HttpClient, HttpErrorResponse } from '@angular/common/http';
import { environment } from '../../environments/environment';
import { UserStorageService } from '../services/storage/user-storage.service';

@Component({
  selector: 'app-contact',
  templateUrl: './contact.component.html',
  styleUrl: './help.component.scss'
})
export class ContactComponent {

  private fb = inject(FormBuilder);
  private http = inject(HttpClient);
  private user = UserStorageService.isCustomerLoggedIn() ? UserStorageService.getUser() : null;

  form = this.fb.nonNullable.group({
    name: [this.user?.name ?? '', [Validators.required, Validators.maxLength(100)]],
    email: [this.user?.email ?? '', [Validators.required, Validators.email]],
    message: ['', [Validators.required, Validators.maxLength(2000)]]
  });
  sending = false;
  sentTo = '';
  error = '';

  invalid(field: 'name' | 'email' | 'message'): boolean {
    const control = this.form.controls[field];
    return control.invalid && control.touched;
  }

  send(): void {
    this.form.markAllAsTouched();
    if (this.form.invalid || this.sending) return;
    this.sending = true;
    this.error = '';
    this.http.post(environment.apiUrl + 'api/contact', this.form.getRawValue()).subscribe({
      next: () => {
        this.sending = false;
        this.sentTo = this.form.getRawValue().email;
      },
      error: (e: HttpErrorResponse) => {
        this.sending = false;
        this.error = e.status === 429
          ? 'You have sent several messages already. Please try again in 15 minutes.'
          : 'Your message was not sent. Please try again in a few minutes.';
      }
    });
  }
}
