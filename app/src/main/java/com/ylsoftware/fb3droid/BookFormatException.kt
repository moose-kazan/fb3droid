package com.ylsoftware.fb3droid

import java.io.IOException

/** The file is malformed, has an unsupported encoding, or does not contain a book. */
class BookFormatException(message: String, cause: Throwable? = null) : IOException(message, cause)
