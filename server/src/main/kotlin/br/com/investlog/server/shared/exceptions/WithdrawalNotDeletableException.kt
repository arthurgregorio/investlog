package br.com.investlog.server.shared.exceptions

import org.springframework.http.HttpStatus.CONFLICT

class WithdrawalNotDeletableException(message: String) : DomainException(CONFLICT, message)
