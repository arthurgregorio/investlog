package br.com.investlog.server.shared.exceptions

import org.springframework.http.HttpStatus.BAD_REQUEST

class InvalidLotUpdateException(
    message: String = "A quantidade das compras não pode ficar abaixo da quantidade já vendida ou resgatada. Desfaça o resgate antes.",
) : DomainException(BAD_REQUEST, message)
