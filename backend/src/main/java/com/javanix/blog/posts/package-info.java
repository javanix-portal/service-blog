/** Posts, tags, likes and public profiles. Other modules use {@link com.javanix.blog.posts.PostAccess} and {@link com.javanix.blog.posts.PostSaved}. */
@org.springframework.modulith.ApplicationModule(displayName = "Posts", allowedDependencies = {"identity", "api"})
package com.javanix.blog.posts;
