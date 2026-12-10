package it.carcode.scanner;
public final class test_activation_form {
    private static void is(boolean value){if(!value)throw new AssertionError();}
    public static void main(String[] args){
        is("012345".equals(ActivationForm.code(" 012345\n")));
        for(String invalid:new String[]{null,"","01234","0123456","12-345","12 345","١٢٣٤٥٦","ABCDEF","ID: 012345"})is(ActivationForm.code(invalid)==null);
        is("Palmare A".equals(ActivationForm.name(" Palmare A ")));
        is("Déposito 2".equals(ActivationForm.name("Déposito 2")));
        is(ActivationForm.name(" ")==null);
        is(ActivationForm.name("x\ny")==null);
        is(ActivationForm.name("x\u202ey")==null);
        is(ActivationForm.name("abcdef".repeat(7))==null);
        is(ActivationForm.rejected("OTP non valido o scaduto").contains("Se è scaduto"));
        is(!ActivationForm.rejected("OTP non valido o scaduto").contains("reset"));
        is(ActivationForm.rejected("Palmare già associato").contains("Verifica lo stato"));
        is(ActivationForm.rejected("Limite palmari raggiunto").contains("posti"));
        is(!ActivationForm.rejected("internal some diagnostic").contains("diagnostic"));
        System.out.println("PASS: strict six digits (including zero), safe clipboard format, bounded local name, clear rejection guidance, no raw server messages.");
    }
}
