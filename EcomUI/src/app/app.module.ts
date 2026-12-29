import { UnhandledErrorHandler } from './services/unhandled-error.handler';
import { ErrorHandler, NgModule, isDevMode } from '@angular/core';
import { BrowserModule } from '@angular/platform-browser';
import { BrowserAnimationsModule } from '@angular/platform-browser/animations';
import { FormsModule, ReactiveFormsModule } from '@angular/forms';
import { HTTP_INTERCEPTORS, HttpClientModule } from '@angular/common/http';
import { StoreModule } from '@ngrx/store';
import { EffectsModule } from '@ngrx/effects';
import { StoreDevtoolsModule } from '@ngrx/store-devtools';
import { MessageService } from 'primeng/api';

import { AppRoutingModule } from './app-routing.module';
import { AppComponent } from './app.component';
import { LoginComponent } from './login/login.component';
import { SignupComponent } from './signup/signup.component';
import { AuthAsideComponent } from './auth-aside/auth-aside.component';
import { TrackOrderComponent } from './track-order/track-order.component';
import { AuthInterceptor } from './services/interceptors/auth.interceptor';
import { authReducer } from './store/auth/auth.reducer';
import { cartReducer } from './store/cart/cart.reducer';
import { CartEffects } from './store/cart/cart.effects';
import { wishlistReducer } from './store/wishlist/wishlist.reducer';
import { WishlistEffects } from './store/wishlist/wishlist.effects';
import { AuthEffects } from './store/auth/auth.effects';
import { PrimeNGModule } from './PrimeNGModule';
import { ReturnsComponent } from './help/returns.component';
import { ContactComponent } from './help/contact.component';
import { NotFoundComponent } from './not-found/not-found.component';

@NgModule({
  declarations: [
    AppComponent,
    LoginComponent,
    SignupComponent,
    AuthAsideComponent,
    TrackOrderComponent,
    ReturnsComponent,
    ContactComponent,
    NotFoundComponent
  ],
  imports: [
    BrowserModule,
    BrowserAnimationsModule,
    AppRoutingModule,
    ReactiveFormsModule,
    FormsModule,
    HttpClientModule,
    PrimeNGModule,
    StoreModule.forRoot({ auth: authReducer, cart: cartReducer, wishlist: wishlistReducer }),
    EffectsModule.forRoot([AuthEffects, CartEffects, WishlistEffects]),
    StoreDevtoolsModule.instrument({ maxAge: 25, logOnly: !isDevMode() })
  ],
  providers: [
    MessageService,
    { provide: ErrorHandler, useClass: UnhandledErrorHandler },
    { provide: HTTP_INTERCEPTORS, useClass: AuthInterceptor, multi: true },
  ],
  bootstrap: [AppComponent]
})
export class AppModule { }
