import { NgModule } from '@angular/core';
import { BrowserModule } from '@angular/platform-browser';
import { FormsModule } from '@angular/forms';
import { HttpClientModule, HTTP_INTERCEPTORS } from '@angular/common/http';
import { IonicModule } from '@ionic/angular';
import { AppRoutingModule } from './app-routing.module';
import { AppComponent } from './app.component';
import { HomePage } from './features/home/home.page';
import { LoginPage } from './features/auth/login.page';
import { PasswordResetPage } from './features/auth/password-reset.page';
import { AuthInterceptor } from './features/auth/auth.interceptor';

@NgModule({
  declarations: [AppComponent, HomePage, LoginPage, PasswordResetPage],
  imports: [BrowserModule, FormsModule, HttpClientModule, IonicModule.forRoot(), AppRoutingModule],
  providers: [{ provide: HTTP_INTERCEPTORS, useClass: AuthInterceptor, multi: true }],
  bootstrap: [AppComponent],
})
export class AppModule {}
