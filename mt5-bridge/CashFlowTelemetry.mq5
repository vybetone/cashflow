// Cash Flow AI — MT5 telemetry bridge (READ-ONLY, DEMO-ONLY)
#property strict
#property version "1.00"
#property description "Reports account telemetry to Cash Flow AI. Does not place, modify, or close orders."

input string CF_ENDPOINT = "https://YOUR_REGION-YOUR_PROJECT.cloudfunctions.net/mt5Telemetry";
input string CF_BEARER_TOKEN = ""; // unique terminal token; never paste into logs/screenshots
input int CF_INTERVAL_SECONDS = 30;
input bool CF_ALLOW_DEMO_ONLY = true;
input string CF_EXPECTED_SERVER_FRAGMENT = ""; // optional server allow-list substring

bool IsDemoAccount()
{
   return (AccountInfoInteger(ACCOUNT_TRADE_MODE) == ACCOUNT_TRADE_MODE_DEMO);
}
string JsonEscape(const string value)
{
   string out = value;
   StringReplace(out, "\\", "\\\\");
   StringReplace(out, "\"", "\\\"");
   StringReplace(out, "\r", "");
   StringReplace(out, "\n", " ");
   return out;
}
string SideFromType(long type)
{
   if(type == POSITION_TYPE_BUY) return "BUY";
   if(type == POSITION_TYPE_SELL) return "SELL";
   return "UNKNOWN";
}
string BuildPositionsJson()
{
   string items = "[";
   bool first = true;
   for(int i=PositionsTotal()-1; i>=0; i--)
   {
      ulong ticket = PositionGetTicket(i);
      if(ticket == 0 || !PositionSelectByTicket(ticket)) continue;
      if(!first) items += ",";
      first = false;
      items += "{";
      items += "\"ticket\":" + IntegerToString((long)ticket) + ",";
      items += "\"symbol\":\"" + JsonEscape(PositionGetString(POSITION_SYMBOL)) + "\",";
      items += "\"side\":\"" + SideFromType(PositionGetInteger(POSITION_TYPE)) + "\",";
      items += "\"volume\":" + DoubleToString(PositionGetDouble(POSITION_VOLUME), 2) + ",";
      items += "\"openPrice\":" + DoubleToString(PositionGetDouble(POSITION_PRICE_OPEN), _Digits) + ",";
      items += "\"currentPrice\":" + DoubleToString(PositionGetDouble(POSITION_PRICE_CURRENT), _Digits) + ",";
      items += "\"sl\":" + DoubleToString(PositionGetDouble(POSITION_SL), _Digits) + ",";
      items += "\"tp\":" + DoubleToString(PositionGetDouble(POSITION_TP), _Digits) + ",";
      items += "\"profit\":" + DoubleToString(PositionGetDouble(POSITION_PROFIT), 2);
      items += "}";
   }
   return items + "]";
}
string BuildPayload()
{
   long mode = AccountInfoInteger(ACCOUNT_TRADE_MODE);
   string modeText = (mode == ACCOUNT_TRADE_MODE_DEMO) ? "DEMO" :
                     (mode == ACCOUNT_TRADE_MODE_REAL) ? "REAL" : "CONTEST";
   string payload = "{";
   payload += "\"schema\":1,";
   payload += "\"terminalId\":\"" + JsonEscape(TerminalInfoString(TERMINAL_NAME)) + "\",";
   payload += "\"accountId\":\"" + IntegerToString(AccountInfoInteger(ACCOUNT_LOGIN)) + "\",";
   payload += "\"server\":\"" + JsonEscape(AccountInfoString(ACCOUNT_SERVER)) + "\",";
   payload += "\"company\":\"" + JsonEscape(AccountInfoString(ACCOUNT_COMPANY)) + "\",";
   payload += "\"reportedMode\":\"" + modeText + "\",";
   payload += "\"currency\":\"" + JsonEscape(AccountInfoString(ACCOUNT_CURRENCY)) + "\",";
   payload += "\"leverage\":" + IntegerToString(AccountInfoInteger(ACCOUNT_LEVERAGE)) + ",";
   payload += "\"balance\":" + DoubleToString(AccountInfoDouble(ACCOUNT_BALANCE), 2) + ",";
   payload += "\"equity\":" + DoubleToString(AccountInfoDouble(ACCOUNT_EQUITY), 2) + ",";
   payload += "\"margin\":" + DoubleToString(AccountInfoDouble(ACCOUNT_MARGIN), 2) + ",";
   payload += "\"freeMargin\":" + DoubleToString(AccountInfoDouble(ACCOUNT_MARGIN_FREE), 2) + ",";
   payload += "\"marginLevel\":" + DoubleToString(AccountInfoDouble(ACCOUNT_MARGIN_LEVEL), 2) + ",";
   payload += "\"positions\":" + BuildPositionsJson() + ",";
   payload += "\"serverTime\":" + IntegerToString((long)TimeTradeServer());
   return payload + "}";
}
void SendTelemetry()
{
   if(!CF_ALLOW_DEMO_ONLY || !IsDemoAccount())
   {
      Print("CashFlow bridge stopped: terminal is not DEMO. No telemetry sent.");
      EventKillTimer();
      return;
   }
   if(StringLen(CF_ENDPOINT) < 12 || StringFind(CF_ENDPOINT, "https://") != 0 ||
      StringLen(CF_BEARER_TOKEN) < 32)
   {
      Print("CashFlow bridge: configure HTTPS endpoint and token (token is not logged).");
      return;
   }
   string server = AccountInfoString(ACCOUNT_SERVER);
   if(CF_EXPECTED_SERVER_FRAGMENT != "" && StringFind(server, CF_EXPECTED_SERVER_FRAGMENT) < 0)
   {
      Print("CashFlow bridge: server allow-list check failed; telemetry not sent.");
      return;
   }
   string headers = "Content-Type: application/json\\r\\nAuthorization: Bearer " + CF_BEARER_TOKEN + "\\r\\n";
   string payload = BuildPayload();
   char data[], result[];
   StringToCharArray(payload, data, 0, WHOLE_ARRAY, CP_UTF8);
   // Remove the C-string terminator; HTTP body must be valid JSON only.
   int dataSize = ArraySize(data);
   if(dataSize > 0) ArrayResize(data, dataSize - 1);
   string responseHeaders;
   ResetLastError();
   int status = WebRequest("POST", CF_ENDPOINT, headers, 8000, data, result, responseHeaders);
   if(status == -1)
   {
      Print("CashFlow telemetry request failed. MT5 error=", GetLastError());
      return;
   }
   Print("CashFlow telemetry HTTP status: ", status);
}
int OnInit()
{
   if(!CF_ALLOW_DEMO_ONLY || !IsDemoAccount())
   {
      Print("CashFlow telemetry EA is DEMO-only. Initialization refused.");
      return INIT_FAILED;
   }
   if(CF_INTERVAL_SECONDS < 15)
   {
      Print("Minimum telemetry interval is 15 seconds.");
      return INIT_PARAMETERS_INCORRECT;
   }
   EventSetTimer(CF_INTERVAL_SECONDS);
   SendTelemetry();
   return INIT_SUCCEEDED;
}
void OnTimer(){ SendTelemetry(); }
void OnTick(){} // telemetry only: no order functions
void OnDeinit(const int reason){ EventKillTimer(); }
