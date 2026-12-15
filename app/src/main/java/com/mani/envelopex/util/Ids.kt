package com.mani.envelopex.util

import java.util.UUID

/** All synced records use durable UUID primary keys so devices can merge independently. */
fun newUuid(): String = UUID.randomUUID().toString()
