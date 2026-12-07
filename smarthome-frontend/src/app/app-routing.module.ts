import { NgModule } from '@angular/core';
import { RouterModule, Routes } from '@angular/router';
import { authGuard } from './features/auth/auth.guard';
import { HomePage } from './features/home/home.page';
import { LoginPage } from './features/auth/login.page';
import { PasswordResetPage } from './features/auth/password-reset.page';

const routes: Routes = [
  { path: 'login', component: LoginPage },
  { path: 'reset-password', component: PasswordResetPage },
  { path: 'app', component: HomePage, canActivate: [authGuard] },
  { path: '', pathMatch: 'full', redirectTo: 'app' },
  { path: '**', redirectTo: 'app' },
];

@NgModule({
  imports: [RouterModule.forRoot(routes)],
  exports: [RouterModule],
})
export class AppRoutingModule {}
