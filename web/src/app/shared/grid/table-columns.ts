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

function actionColumn(actions: RowAction[]): ColDef<Row> {
  return {
    headerName: 'Thao tác',
    cellRenderer: ActionCell,
    cellRendererParams: { actions },
    width: 120,
    minWidth: 120,
    flex: 0,
    sortable: false,
    filter: false,
  };
}

/** Bố cục bảng chung: STT, các cột dữ liệu, rồi Thao tác nếu màn hình có hành động. */
export function tableColumns(columns: ColDef<Row>[], actions: RowAction[] = []): ColDef<Row>[] {
  return [INDEX_COLUMN, ...columns, ...(actions.length > 0 ? [actionColumn(actions)] : [])];
}
