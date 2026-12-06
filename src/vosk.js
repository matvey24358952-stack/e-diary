import { registerPlugin } from '@capacitor/core'

const VoskSpeech = registerPlugin('VoskSpeech')

export function isVoskAvailable() {
  try {
    return Boolean(window.Capacitor?.isNativePlatform?.())
  } catch {
    return false
  }
}

function parseError(error) {
  const message = String(error?.message || error || 'error')
  return message
}

/**
 * Offline recognition through Vosk (Android only).
 * Callbacks: onPartial(text), onFinal(text), onEnd(), onError(code).
 */
export async function startVosk({ onPartial, onFinal, onEnd, onError }) {
  const listeners = []
  let closed = false

  const cleanup = () => {
    if (closed) return
    closed = true
    for (const handle of listeners) {
      try {
        handle.remove()
      } catch {
        /* ignore */
      }
    }
    listeners.length = 0
  }

  const finish = () => {
    cleanup()
    onEnd?.()
  }

  listeners.push(
    await VoskSpeech.addListener('partial', (data) => {
      if (data?.text) onPartial?.(data.text)
    })
  )
  listeners.push(
    await VoskSpeech.addListener('result', (data) => {
      if (data?.text) onFinal?.(data.text)
    })
  )
  listeners.push(await VoskSpeech.addListener('end', finish))
  listeners.push(
    await VoskSpeech.addListener('error', (data) => {
      cleanup()
      onError?.(parseError(data))
    })
  )

  try {
    await VoskSpeech.start({})
  } catch (error) {
    cleanup()
    throw new Error(parseError(error))
  }

  return {
    stop: async () => {
      try {
        await VoskSpeech.stop()
      } catch {
        /* already stopped */
      }
      cleanup()
    }
  }
}
