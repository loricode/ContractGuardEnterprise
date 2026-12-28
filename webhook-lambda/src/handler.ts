import { GetSecretValueCommand, SecretsManagerClient } from '@aws-sdk/client-secrets-manager';
import { SendMessageCommand, SQSClient } from '@aws-sdk/client-sqs';
import { enqueue, type Dependencies } from './enqueue';

const secrets = new SecretsManagerClient({});
const sqs = new SQSClient({});

function requiredEnv(name: string): string {
  const value = process.env[name];
  if (!value) {
    throw new Error(`Falta la variable de entorno ${name}`);
  }
  return value;
}

const dependencies: Dependencies = {
  async readSecret(secretId) {
    const result = await secrets.send(new GetSecretValueCommand({ SecretId: secretId }));
    return result.SecretString ?? '';
  },
  async sendMessage(body) {
    const result = await sqs.send(
      new SendMessageCommand({ QueueUrl: requiredEnv('QUEUE_URL'), MessageBody: body }),
    );
    return result.MessageId ?? '';
  },
};

export const handler = (event: unknown) => enqueue(requiredEnv('SECRET_ID'), event, dependencies);
