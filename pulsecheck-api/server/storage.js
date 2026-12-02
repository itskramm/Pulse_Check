import { S3Client, PutObjectCommand, GetObjectCommand, DeleteObjectCommand } from '@aws-sdk/client-s3';
import { Readable } from 'node:stream';

export function storage(config) {
  const client = new S3Client({
    region: 'auto', requestChecksumCalculation: 'WHEN_REQUIRED', responseChecksumValidation: 'WHEN_REQUIRED', endpoint: `https://${config.R2_ACCOUNT_ID}.r2.cloudflarestorage.com`,
    credentials: { accessKeyId: config.R2_ACCESS_KEY_ID, secretAccessKey: config.R2_SECRET_ACCESS_KEY }
  });
  const Bucket = config.R2_BUCKET;
  return {
    async put(Key, body, options) {
      await client.send(new PutObjectCommand({ Bucket, Key, Body: Readable.fromWeb(body),
        ContentLength: options.size, ContentType: 'video/mp4' }));
    },
    async get(Key) {
      try {
        const result = await client.send(new GetObjectCommand({ Bucket, Key }));
        return { body: result.Body.transformToWebStream(), size: result.ContentLength };
      } catch (error) {
        if (error.name === 'NoSuchKey') return null;
        throw error;
      }
    },
    async delete(Key) { await client.send(new DeleteObjectCommand({ Bucket, Key })); }
  };
}
