package com.desarrollodroide.nextcloudapps.network.api

/**
 * The server went well, and what it answered is not what this app knows how to read: a version that is not known yet, or
 * something between the two that answers in its place. Nothing can be said about what was asked for.
 */
class UnreadableAnswerException(cause: Throwable) : Exception(null, cause)
