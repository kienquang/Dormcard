import { AG_GRID_LOCALE_VN } from '@ag-grid-community/locale';
import { AllCommunityModule as AllChartsModule, ModuleRegistry as ChartsRegistry } from 'ag-charts-community';
import { AllCommunityModule, ModuleRegistry, colorSchemeVariable, provideGlobalGridOptions, themeAlpine } from 'ag-grid-community';

/** Giao diện bảng Alpine cho mọi màn hình; chỉ đổi phông chữ và màu nhấn cho khớp trang. */
const appTheme = themeAlpine
  .withPart(colorSchemeVariable)
  .withParams({ fontFamily: 'inherit', accentColor: '#c8102e' });

/** Đặt chế độ sáng/tối của bảng theo cài đặt hệ thống, giống trang. */
function followSystemColorScheme(): void {
  const query = window.matchMedia('(prefers-color-scheme: dark)');
  const apply = () => {
    document.body.dataset['agThemeMode'] = query.matches ? 'dark' : 'light';
  };
  apply();
  query.addEventListener('change', apply);
}

/** Gọi một lần trước khi khởi động ứng dụng: đăng ký module AG Grid và AG Charts, chọn giao diện và ngôn ngữ tiếng Việt. */
export function setupAg(): void {
  ModuleRegistry.registerModules([AllCommunityModule]);
  ChartsRegistry.registerModules([AllChartsModule]);
  provideGlobalGridOptions({ theme: appTheme, localeText: AG_GRID_LOCALE_VN });
  followSystemColorScheme();
}
