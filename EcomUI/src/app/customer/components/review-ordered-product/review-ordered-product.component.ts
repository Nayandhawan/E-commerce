import { errorMessage } from '../../../services/error-message';
import { Component } from '@angular/core';
import { FormBuilder, FormGroup, Validators } from '@angular/forms';
import { MessageService } from 'primeng/api';
import { CustomerService } from '../../services/customer.service';
import { ActivatedRoute, Router } from '@angular/router';

@Component({
  selector: 'app-review-ordered-product',
  templateUrl: './review-ordered-product.component.html',
  styleUrl: './review-ordered-product.component.scss'
})
export class ReviewOrderedProductComponent {

  productId: number;
  reviewForm: FormGroup;
  selectedFile: File | null;
  imagePreview: string | ArrayBuffer | null;

  constructor(private fb: FormBuilder,
    private messageService: MessageService,
    private customerService:CustomerService,
    private router: Router,
    private activatedRoute: ActivatedRoute
  ){}

  ngOnInit(){
    this.productId = this.activatedRoute.snapshot.params['productId'];
    this.reviewForm = this.fb.group({
      rating: [null, [Validators.required]],
      description: [null, [Validators.required]],

    })
  }

  onfileSelected(event: any){
    this.selectedFile = event.target.files[0];
    this.previewImage();
  }

  previewImage(){
    const reader = new FileReader();
    reader.onload =() =>{
      this.imagePreview = reader.result;
    }
    reader.readAsDataURL(this.selectedFile);
  }

  submitForm(){
    const formdata: FormData = new FormData();
    if (this.selectedFile) formdata.append('img', this.selectedFile);
    formdata.append('productId',this.productId.toString());
    formdata.append('rating',this.reviewForm.get('rating').value);
    formdata.append('description', this.reviewForm.get('description').value);

    this.customerService.giveReview(formdata).subscribe({
      next: () => {
        this.messageService.add({ severity: 'success', summary: 'Success', detail: 'Review Posted Successfully', life: 5000 });
        this.router.navigateByUrl('/customer/my_orders');
      },
      error: (err) => this.messageService.add({ severity: 'error', summary: 'Error', detail: errorMessage(err, 'Could not post your review'), life: 5000 })
    });
  }

}
