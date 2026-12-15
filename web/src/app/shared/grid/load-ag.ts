let ready: Promise<void> | undefined;

/**
 * Nạp và cấu hình AG Grid, AG Charts đúng một lần, khi người dùng đã đăng nhập và sắp vào cổng của mình.
 * Trang đăng nhập không cần các thư viện này nên không phải tải chúng.
 */
export function loadAg(): Promise<void> {
  ready ??= import('./grid-setup').then((module) => module.setupAg());
  return ready;
}
