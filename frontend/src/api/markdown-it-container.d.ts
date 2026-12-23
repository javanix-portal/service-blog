declare module 'markdown-it-container' {
  import type MarkdownIt from 'markdown-it'
  import type Token from 'markdown-it/lib/token.mjs'

  export interface ContainerOptions {
    render?: (tokens: Token[], index: number) => string
  }

  const container: (markdown: MarkdownIt, name: string, options?: ContainerOptions) => void
  export default container
}
