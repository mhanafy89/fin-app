package app.finapp.money;

import app.finapp.common.ApiException;

public class InvalidMoneyException extends ApiException {

    private static final long serialVersionUID = 1L;

    public InvalidMoneyException(String code, String message) {
        super(org.springframework.http.HttpStatus.UNPROCESSABLE_CONTENT, code, message);
    }
}
