using UnityEngine;

namespace Telecyclette
{
    public static class CommonUtils
    {
        public static void DebugLog(string msg)
        {
            Debug.Log(msg);
        }
        
        public static string GenerateBasicAccessAuthenticationHeader(string username, string password)
        {
            string auth = username + ":" + password;
            auth = System.Convert.ToBase64String(System.Text.Encoding.GetEncoding("ISO-8859-1").GetBytes(auth));
            auth = "Basic " + auth;
            
            return auth;
        }
    }
}