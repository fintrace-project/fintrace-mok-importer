package com.github.melancholic.fintrace.importer.exception

class InvalidChronicleException(
    message: String,
    cause: Throwable? = null
) : InvalidMokDumpException(message, cause)
