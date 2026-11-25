package at.spengergasse.VAG_Diplomarbeit.exception;

import java.util.Optional;

public class EmptyOptionalExeption extends RuntimeException{

    private EmptyOptionalExeption(String message){

        super(message);
    }


    public static <T> EmptyOptionalExeption EmptyOptionalfromDb(Optional<T> optional) {

        var msg = "the Optional from (%s) is Empty, check your Methode again ".formatted(optional);
        return new EmptyOptionalExeption(msg);
    }
    public static <T> EmptyOptionalExeption NoEntityInDBExeption(String entityTitel) {

        var msg = "the Entity from (%s) is Does not Exist in Database, check your Methode again ".formatted(entityTitel);
        return new EmptyOptionalExeption(msg);
    }
}
