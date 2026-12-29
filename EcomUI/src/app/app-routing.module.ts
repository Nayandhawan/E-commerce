import { NgModule } from '@angular/core';
import { RouterModule, Routes } from '@angular/router';
import { LoginComponent } from './login/login.component';
import { SignupComponent } from './signup/signup.component';
import { TrackOrderComponent } from './track-order/track-order.component';
import { NotFoundComponent } from './not-found/not-found.component';

import { roleGuard, shopGuard } from './services/auth/role.guard';

const routes: Routes = [
  { path: '', redirectTo: 'customer/dashboard', pathMatch: 'full' },
  { path: 'login', component: LoginComponent },
  { path: 'signup', component: SignupComponent },
  { path: 'order', canActivate: [roleGuard('CUSTOMER')], component: TrackOrderComponent },
  { path: 'customer', canActivate: [shopGuard], loadChildren: () => import('./customer/customer.module').then(m => m.CustomerModule) },
  { path: 'admin', canActivate: [roleGuard('ADMIN')], loadChildren: () => import('./admin/admin.module').then(m => m.AdminModule) },
  { path: '**', component: NotFoundComponent }
];

@NgModule({
  imports: [RouterModule.forRoot(routes)],
  exports: [RouterModule]
})
export class AppRoutingModule { }
