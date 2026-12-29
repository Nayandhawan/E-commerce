import { Component } from '@angular/core';
import { FormBuilder, FormGroup, Validators } from '@angular/forms';
import { ActivatedRoute } from '@angular/router';
import { AuthService } from '../services/auth/auth.service';

@Component({
  selector: 'app-track-order',
  templateUrl: './track-order.component.html',
  styleUrl: './track-order.component.scss'
})
export class TrackOrderComponent {

  searchOrderForm: FormGroup;
  order: any;
  notFound = false;

  constructor(private fb: FormBuilder,
    private authService: AuthService,
    private route: ActivatedRoute){}


    ngOnInit(){
      this.searchOrderForm = this.fb.group({
        trackingId: [this.route.snapshot.queryParams['id'] ?? null, [Validators.required]]
      });
      if (this.searchOrderForm.valid) this.submitForm();
    }

    submitForm(){
      this.order = null;
      this.notFound = false;
      this.authService.getOrderByTrackingId(this.searchOrderForm.get('trackingId').value.trim()).subscribe({
        next: res => this.order = res,
        error: () => this.notFound = true
      });
    }

}
