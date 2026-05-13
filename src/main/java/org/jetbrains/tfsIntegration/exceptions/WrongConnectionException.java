package org.jetbrains.tfsIntegration.exceptions;

public class WrongConnectionException extends UnauthorizedException {
  public WrongConnectionException(String user) {
    super("Existing connection to server was started by another user:" + user);
  }
}
