import { errorMessage } from '../../../services/error-message';
import { Component, ViewEncapsulation } from '@angular/core';
import { AdminService } from '../../service/admin.service';
import { MessageService } from 'primeng/api';

@Component({
  selector: 'app-orders',
  templateUrl: './orders.component.html',
  styleUrl: './orders.component.scss',
  encapsulation: ViewEncapsulation.None
})
export class OrdersComponent {

  orders: any;
  displayedColumns: string[] = ['trackingId', 'userName', 'amount', 'description', 'address', 'date', 'status', 'action'];

  constructor(
    private adminService: AdminService,
    private messageService: MessageService
  ){}

  ngOnInit(){
    this.getPlacedOrders();
  }

  getPlacedOrders(){
    this.adminService.getPlacedOrders().subscribe(res =>{
      this.orders = res;
    })
  }

  changeOrderStatus(orderId: number, status: string){
    this.adminService.changeOrderStatus(orderId, status).subscribe({
      next: () => this.messageService.add({ severity: 'success', summary: 'Success', detail: 'Order status changed successfully', life: 5000 }),
      error: (err) => this.messageService.add({ severity: 'error', summary: 'Error', detail: errorMessage(err, 'Could not change the status'), life: 5000 })
    }).add(() => this.getPlacedOrders());
  }

  processReturn(orderId: number, action: string) {
    this.adminService.processReturn(orderId, action).subscribe({
      next: () => {
        const label = action === 'approve' ? 'Return Approved' : 'Return Rejected';
        this.messageService.add({ severity: 'success', summary: label, detail: `Return has been ${action}d.`, life: 4000 });
        this.getPlacedOrders();
      },
      error: () => {
        this.messageService.add({ severity: 'error', summary: 'Error', detail: 'Could not process return.', life: 4000 });
      }
    });
  }
}
