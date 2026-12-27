package br.com.investlog.server.shared.validation

import tools.jackson.core.JsonParser
import tools.jackson.databind.DeserializationContext
import tools.jackson.databind.deser.jdk.StringDeserializer

class TrimmedStringDeserializer : StringDeserializer() {

    override fun deserialize(parser: JsonParser, context: DeserializationContext): String? =
        super.deserialize(parser, context)?.trim()
}
