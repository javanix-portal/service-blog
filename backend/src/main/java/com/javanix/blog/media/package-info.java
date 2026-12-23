/**
 * Post images: upload and processing (libvips, SVG sanitizing), reads after the post access check, the per-account quota, orphan
 * removal on save and the retryable deletion of files. The only module that touches the media volume.
 */
@org.springframework.modulith.ApplicationModule(displayName = "Media", allowedDependencies = {"posts", "identity", "api"})
package com.javanix.blog.media;
