# Blog review lessons

- Always authorize the owner and post before reading a media file from disk.
- A media asset belongs to one post and cannot be reused by another post.
- Save cleanup is part of the post write contract. Database/file failures must leave a retryable cleanup record and must never delete another post's files.
- Keep Markdown source in the database; binary upload bytes belong to the media module and must never be embedded as Base64 in Markdown.
