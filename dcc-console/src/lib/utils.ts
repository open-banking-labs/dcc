import { type ClassValue, clsx } from 'clsx'
import { twMerge } from 'tailwind-merge'

/** shadcn/ui 的类名合并工具：clsx 负责条件拼接，tailwind-merge 负责冲突消解。 */
export function cn(...inputs: ClassValue[]) {
  return twMerge(clsx(inputs))
}
