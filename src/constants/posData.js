// Constants and Mock Database for POS Embedded OS Simulator

export const PROCESSORS = [
  { id: 'fiserv', name: 'Fiserv / First Data', code: 'PRC-01', speed: '250ms', protocol: 'ISO-8583 v93', active: true },
  { id: 'transbank', name: 'Transbank Network', code: 'PRC-02', speed: '310ms', protocol: 'ISO-8583 v87', active: true },
  { id: 'visanet', name: 'VisaNet / Clover Core', code: 'PRC-03', speed: '190ms', protocol: 'JSON/REST TLS1.3', active: true },
  { id: 'redcard', name: 'Redecard / Cielo Interbank', code: 'PRC-04', speed: '280ms', protocol: 'ISO-8583 v93', active: true },
];

export const BANKS = [
  { id: 'santander', name: 'Banco Santander', code: 'BNK-001', color: '#ec0000', apiEndpoint: 'https://api.santander.bank/v2/iso8583' },
  { id: 'bbva', name: 'BBVA Bancomer', code: 'BNK-012', color: '#004481', apiEndpoint: 'https://api.bbva.bank/v1/auth' },
  { id: 'bcp', name: 'Banco de Crédito (BCP)', code: 'BNK-057', color: '#002a8f', apiEndpoint: 'https://api.viabcp.bank/iso' },
  { id: 'itau', name: 'Banco Itaú', code: 'BNK-091', color: '#ec6608', apiEndpoint: 'https://api.itau.bank/pay' },
];

export const MOCK_CARDS = [
  {
    id: 'card_credit_visa',
    pan: '4532 8912 3456 7890',
    cardholder: 'CARLOS M. GONZALEZ',
    type: 'CREDITO',
    brand: 'VISA',
    exp: '12/28',
    cvv: '321',
    pin: '1234',
    bankId: 'santander',
    bankName: 'Banco Santander',
    creditLimit: 50000.00,
    creditUsed: 12400.00, // Available: 37600
    accountBalance: null, // Credit cards do not use account balance directly
    aid: 'A0000000031010',
    chipSupported: true,
    swipeSupported: true,
    nfcSupported: true,
  },
  {
    id: 'card_credit_mc',
    pan: '5412 7531 9988 1122',
    cardholder: 'VALENTINA R. ROJAS',
    type: 'CREDITO',
    brand: 'MASTERCARD',
    exp: '09/27',
    cvv: '884',
    pin: '4321',
    bankId: 'bbva',
    bankName: 'BBVA Bancomer',
    creditLimit: 15000.00,
    creditUsed: 14800.00, // Available: 200 (Low limit test)
    accountBalance: null,
    aid: 'A0000000041010',
    chipSupported: true,
    swipeSupported: true,
    nfcSupported: true,
  },
  {
    id: 'card_debit_santander',
    pan: '4026 1144 8899 5511',
    cardholder: 'ANDRES P. SILVA',
    type: 'DEBITO',
    brand: 'VISA DEBIT',
    exp: '06/29',
    cvv: '109',
    pin: '9988',
    bankId: 'santander',
    bankName: 'Banco Santander',
    creditLimit: null,
    accountBalance: 12500.00, // Debit uses balance directly at Bank
    aid: 'A0000000032020',
    chipSupported: true,
    swipeSupported: true,
    nfcSupported: true,
  },
  {
    id: 'card_debit_bcp',
    pan: '4214 3322 1100 4455',
    cardholder: 'SOFIA E. TORRES',
    type: 'DEBITO',
    brand: 'VISA DEBIT',
    exp: '11/26',
    cvv: '442',
    pin: '5566',
    bankId: 'bcp',
    bankName: 'Banco de Crédito (BCP)',
    creditLimit: null,
    accountBalance: 350.00, // Insufficient balance test
    aid: 'A0000000032020',
    chipSupported: true,
    swipeSupported: false,
    nfcSupported: true,
  },
  {
    id: 'nfc_smartwatch_apple',
    pan: '4890 0011 2233 4455',
    cardholder: 'MIGUEL SMARTWATCH (APPLE PAY)',
    type: 'CREDITO',
    brand: 'VISA DIGITAL TOKEN',
    exp: '04/30',
    cvv: '000',
    pin: '1234',
    bankId: 'itau',
    bankName: 'Banco Itaú',
    creditLimit: 100000.00,
    creditUsed: 5000.00,
    accountBalance: null,
    aid: 'A0000000031010-TOKEN',
    chipSupported: false,
    swipeSupported: false,
    nfcSupported: true,
    isSmartwatch: true,
  }
];

export const ISO_RESPONSE_CODES = {
  '00': { message: 'APROBADA', description: 'Transacción autorizada con éxito' },
  '51': { message: 'FONDOS INSUFICIENTES', description: 'El saldo/línea no cubre el monto' },
  '55': { message: 'PIN INCORRECTO', description: 'Validación de seguridad de PIN fallida' },
  '14': { message: 'TARJETA INVALIDA', description: 'Número de tarjeta o Track 2 erróneo' },
  '91': { message: 'BANCO NO RESPONDE', description: 'Timeout en conexión con red bancaria' },
  '96': { message: 'ERROR SISTEMA POS', description: 'Fallo general del kernel POS HAL' }
};

export const INITIAL_MERCHANT = {
  name: 'SUPERMERCADO CENTRAL POS',
  rut: '76.432.190-K',
  terminalId: 'POS-774921',
  merchantId: 'MER-8894102',
  currency: 'USD',
  currencySymbol: '$'
};
