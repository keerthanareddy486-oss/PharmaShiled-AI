package com.pharmashiled.pharmashiled.service;

public class DuplicateAccountException extends RuntimeException {

    public DuplicateAccountException() {
        super("An account with that email or username already exists.");
    }
}
