import { ColDef } from 'ag-grid-community';

import { ActionCell, RowAction } from './action-cell';
import { Row } from './grid-columns';

/** Cột số thứ tự theo vị trí đang hiển thị. */
const INDEX_COLUMN: ColDef<Row> = {
  headerName: 'STT',
  valueGetter: (params) => (params.node?.rowIndex ?? 0) + 1,
  width: 80,
  minWidth: 70,
  flex: 0,
  sortable: false,
  filter: false,
};

/** Mỗi nút biểu tượng chiếm ~36px cộng khoảng cách; cột đủ rộng để không nút nào bị che. */
const ACTION_BUTTON_WIDTH = 42;
const ACTION_PADDING = 24;
const MIN_ACTION_WIDTH = 120;

function actionColumn(actions: RowAction[]): ColDef<Row> {
  const width = Math.max(MIN_ACTION_WIDTH, ACTION_PADDING + actions.length * ACTION_BUTTON_WIDTH);
  return {
    headerName: 'Thao tác',
    cellRenderer: ActionCell,
    cellRendererParams: { actions },
    width,
    minWidth: width,
    flex: 0,
    // Ghim phải để nút thao tác luôn thấy khi bảng cuộn ngang.
    pinned: 'right',
    lockPinned: true,
    sortable: false,
    filter: false,
  };
}

/** Bố cục bảng chung: STT, các cột dữ liệu, rồi Thao tác nếu màn hình có hành động. */
export function tableColumns(columns: ColDef<Row>[], actions: RowAction[] = []): ColDef<Row>[] {
  return [INDEX_COLUMN, ...columns, ...(actions.length > 0 ? [actionColumn(actions)] : [])];
}
