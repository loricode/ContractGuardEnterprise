import { describe, expect, it, vi } from 'vitest';
import { enqueue } from '../src/enqueue';

describe('enqueue', () => {
  it('envía el mensaje sin incluir el secreto', async () => {
    const sendMessage = vi.fn(async (_body: string) => 'message-1');
    const result = await enqueue('conexion', { pullRequest: 7 }, {
      readSecret: async () => 'valor-secreto',
      sendMessage,
    });

    expect(result).toEqual({ messageId: 'message-1' });
    expect(sendMessage).toHaveBeenCalledExactlyOnceWith('{"pullRequest":7}');
  });

  it('no envía nada si el secreto está vacío', async () => {
    const sendMessage = vi.fn(async (_body: string) => 'message-1');

    await expect(
      enqueue('conexion', {}, { readSecret: async () => '', sendMessage }),
    ).rejects.toThrow('vacío');
    expect(sendMessage).not.toHaveBeenCalled();
  });
});
