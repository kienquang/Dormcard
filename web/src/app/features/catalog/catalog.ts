import { AdminApi } from '../../core/admin.api';

export interface CatalogOption {
  value: number | string;
  label: string;
}

export interface CatalogField {
  key: string;
  label: string;
  type: 'text' | 'number' | 'month' | 'select';
  maxLength?: number;
  min?: number;
  max?: number;
  /** Danh sách lựa chọn cho trường select, nạp khi mở hộp thoại. */
  options?: (api: AdminApi) => Promise<CatalogOption[]>;
}

/** Cấu hình một màn danh mục có thêm, xem, sửa. Mọi trường đều bắt buộc. */
export interface CatalogConfig {
  /** Tên một mục, dùng trong tiêu đề hộp thoại: "tòa nhà", "phòng". */
  itemName: string;
  fields: CatalogField[];
  /** false: chỉ thêm và xem, backend không có API sửa. */
  editable?: boolean;
  /** Màn phòng: cho xếp sinh viên chưa có phòng vào phòng, bằng tay hoặc tự động. */
  assignStudents?: boolean;
}

export const BUILDING_CATALOG: CatalogConfig = {
  itemName: 'tòa nhà',
  fields: [
    { key: 'code', label: 'Mã tòa', type: 'text', maxLength: 8 },
    { key: 'name', label: 'Tên tòa', type: 'text', maxLength: 100 },
  ],
};

export const ROOM_CATALOG: CatalogConfig = {
  itemName: 'phòng',
  assignStudents: true,
  fields: [
    {
      key: 'buildingId',
      label: 'Tòa nhà',
      type: 'select',
      options: async (api) =>
        (await api.buildings()).map((building) => ({ value: building.id, label: `${building.code} - ${building.name}` })),
    },
    { key: 'code', label: 'Mã phòng', type: 'text', maxLength: 8 },
    { key: 'capacity', label: 'Sức chứa', type: 'number', min: 1, max: 20 },
  ],
};

const choices = (...pairs: [number | string, string][]) => async (): Promise<CatalogOption[]> =>
  pairs.map(([value, label]) => ({ value, label }));

const METER_KINDS = choices(['ELECTRIC', 'Điện'], ['WATER', 'Nước']);

export const TERMINAL_CATALOG: CatalogConfig = {
  itemName: 'thiết bị',
  editable: false,
  fields: [
    { key: 'terminalId', label: 'Mã thiết bị', type: 'number', min: 1 },
    { key: 'type', label: 'Loại', type: 'select', options: choices([1, 'Cổng ra vào'], [2, 'Thu phí']) },
    { key: 'name', label: 'Tên', type: 'text', maxLength: 100 },
  ],
};

export const METER_CATALOG: CatalogConfig = {
  itemName: 'chỉ số công tơ',
  editable: false,
  fields: [
    {
      key: 'roomId',
      label: 'Phòng',
      type: 'select',
      options: async (api) =>
        (await api.rooms()).map((room) => ({ value: room.id, label: `${room.buildingCode}-${room.code}` })),
    },
    { key: 'kind', label: 'Loại', type: 'select', options: METER_KINDS },
    { key: 'period', label: 'Kỳ', type: 'month' },
    { key: 'reading', label: 'Chỉ số', type: 'number', min: 0 },
  ],
};

export const TARIFF_CATALOG: CatalogConfig = {
  itemName: 'đơn giá',
  editable: false,
  fields: [
    { key: 'kind', label: 'Loại', type: 'select', options: METER_KINDS },
    { key: 'unitPrice', label: 'Đơn giá (đồng)', type: 'number', min: 1 },
    { key: 'validFrom', label: 'Áp dụng từ kỳ', type: 'month' },
  ],
};
