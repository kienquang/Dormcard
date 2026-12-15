export const PHOTO_WIDTH = 300;
export const PHOTO_HEIGHT = 400;
const JPEG_QUALITY = 0.85;

export interface Crop {
  x: number;
  y: number;
  width: number;
  height: number;
}

/** Vùng giữa ảnh gốc có cùng tỉ lệ 3:4 với ảnh thẻ. */
export function centerCrop(width: number, height: number): Crop {
  const ratio = PHOTO_WIDTH / PHOTO_HEIGHT;
  const cropWidth = Math.min(width, height * ratio);
  const cropHeight = cropWidth / ratio;
  return { x: (width - cropWidth) / 2, y: (height - cropHeight) / 2, width: cropWidth, height: cropHeight };
}

/** Cắt giữa và thu nhỏ ảnh người dùng chọn thành JPEG 300x400 trước khi gửi lên. */
export async function toCardPhoto(file: Blob): Promise<Blob> {
  const image = await createImageBitmap(file);
  const canvas = document.createElement('canvas');
  canvas.width = PHOTO_WIDTH;
  canvas.height = PHOTO_HEIGHT;
  const context = canvas.getContext('2d')!;
  context.fillStyle = '#fff';
  context.fillRect(0, 0, PHOTO_WIDTH, PHOTO_HEIGHT);
  const crop = centerCrop(image.width, image.height);
  context.drawImage(image, crop.x, crop.y, crop.width, crop.height, 0, 0, PHOTO_WIDTH, PHOTO_HEIGHT);
  image.close();
  return new Promise((resolve, reject) =>
    canvas.toBlob((blob) => (blob ? resolve(blob) : reject(new Error('toBlob'))), 'image/jpeg', JPEG_QUALITY),
  );
}

/** Chip chỉ chứa được ảnh JPEG tối đa 4096 byte. */
export const CHIP_PHOTO_MAX_BYTES = 4096;
const CHIP_SIZES = [
  { width: 96, height: 128 },
  { width: 72, height: 96 },
  { width: 48, height: 64 },
];
const CHIP_QUALITIES = [0.8, 0.65, 0.5, 0.35, 0.2];

/** Thu nhỏ ảnh thẻ cho vừa chip: giảm chất lượng trước, rồi mới giảm kích thước. */
export async function toChipPhoto(photo: Blob): Promise<Blob> {
  const image = await createImageBitmap(photo);
  try {
    const crop = centerCrop(image.width, image.height);
    for (const size of CHIP_SIZES) {
      const canvas = document.createElement('canvas');
      canvas.width = size.width;
      canvas.height = size.height;
      const context = canvas.getContext('2d')!;
      context.drawImage(image, crop.x, crop.y, crop.width, crop.height, 0, 0, size.width, size.height);
      for (const quality of CHIP_QUALITIES) {
        const blob = await new Promise<Blob | null>((resolve) => canvas.toBlob(resolve, 'image/jpeg', quality));
        if (blob && blob.size <= CHIP_PHOTO_MAX_BYTES) {
          return blob;
        }
      }
    }
    throw new Error('Không thu nhỏ được ảnh xuống dưới 4 KB');
  } finally {
    image.close();
  }
}
