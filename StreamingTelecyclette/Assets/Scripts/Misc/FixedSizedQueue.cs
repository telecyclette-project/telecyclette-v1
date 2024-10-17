using System.Collections.Generic;

namespace Telecyclette
{
    public class FixedSizedQueue<T> : Queue<T>
    {
        public int Size { get; private set; }

        public FixedSizedQueue(int size)
        {
            Size = size;
        }

        public new void Enqueue(T obj)
        {
            while (Count > Size)
                Dequeue();
            
            base.Enqueue(obj);
        }
    }
}